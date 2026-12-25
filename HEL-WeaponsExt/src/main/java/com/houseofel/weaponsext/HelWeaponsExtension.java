package com.houseofel.weaponsext;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDamageCause;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.cloudburstmc.protocol.bedrock.packet.AnimateEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.MobEffectPacket;
import org.cloudburstmc.protocol.bedrock.packet.SpawnParticleEffectPacket;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.bedrock.SessionJoinEvent;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.level.EffectType;
import org.geysermc.geyser.session.GeyserSession;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * HEL-WeaponsExt: draws HEL-Weapons' effects for Bedrock viewers. Holds NO weapon logic: HEL-Weapons fires a
 * WeaponFxEvent for every Bedrock-side effect and this extension only renders it:
 * <ul>
 *   <li>carrier: a hidden text_display that must become a pack custom entity (slash / smear, or Pact's link cubes,
 *       whose carrier rides the covered player) on Bedrock;</li>
 *   <li>animate: Kyle's third-person clip on a player (AnimateEntityPacket, the packet behind /playanimation);</li>
 *   <li>particle: a pack particle (hit sparks, transform implode / streaks / burst / ring / fade);</li>
 *   <li>hud: hidden HUD data for one player (the Umbra bar), as a "tip" text message - the same channel Geyser's own
 *       attack-cooldown indicator uses (GeyserSession#sendJsonUIData); Geyser's integrated pack keeps tips off the
 *       screen and the HEL-Weapons pack's HUD reads it.</li>
 * </ul>
 * The two packets go through GeyserSession#sendUpstreamPacket, a Geyser internal (not public API) verified against
 * Geyser-Spigot 2.12.1-b1276, the jar both the dev and live servers run.
 */
public class HelWeaponsExtension implements Extension {
    private static final String WEAPONS_PLUGIN = "HEL-Weapons";
    private static final String EVENT_CLASS = "com.houseofel.weapons.fx.WeaponFxEvent";

    private final Map<String, CustomEntityDefinition> defs = new ConcurrentHashMap<>();
    /** Carrier UUID -> what Bedrock should draw. Filled on the main thread BEFORE the carrier is shown to anyone. */
    private final Map<UUID, Drawn> carriers = new ConcurrentHashMap<>();

    private static final class Drawn {
        final CustomEntityDefinition def;
        final float scale;
        /** Read on every viewer's network thread when the carrier reaches them. */
        volatile int variant;

        Drawn(CustomEntityDefinition def, float scale, int variant) {
            this.def = def;
            this.scale = scale;
            this.variant = variant;
        }
    }

    /** Which fog of ours each player has, and how often each was held (an old safety timer must not end a new hold). */
    private final Map<UUID, String> fogs = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> holds = new ConcurrentHashMap<>();
    private Plugin host;
    private Listener hook;
    private long animations, particles, swapped, effects;

    @Subscribe
    public void onDefineEntities(GeyserDefineEntitiesEvent event) {
        for (String id : FxMessage.ENTITIES) {
            CustomEntityDefinition def = CustomEntityDefinition.of(Identifier.of(id));
            event.register(def);
            defs.put(id, def);
        }
        logger().info("Registered " + defs.size() + " custom entities, " + ScytheEntities.ALL.size() + " of them the scythe's, " + LeekEntities.ALL.size() + " the leek's");
    }

    /** Input diagnostics (InputTap): off unless dataFolder/input-tap exists. */
    @Subscribe
    public void onJoin(SessionJoinEvent event) {
        if (event.connection().javaUuid() != null) fogs.remove(event.connection().javaUuid());   // a new session has none
        try {
            if (event.connection() instanceof org.geysermc.geyser.session.GeyserSession gs) {
                InputTap.install(gs, dataFolder(), msg -> logger().info(msg), this::leaveSeat);
            }
        } catch (RuntimeException | LinkageError e) {
            logger().warning("input tap not installed: " + e);
        }
    }

    @Subscribe
    public void onPostInit(GeyserPostInitializeEvent event) {
        host = Bukkit.getPluginManager().getPlugin("Geyser-Spigot");
        if (host == null) {
            logger().error("Geyser-Spigot plugin not found; HEL-Weapons effects are off for Bedrock");
            return;
        }
        // next tick: every plugin (HEL-Weapons included) has finished enabling by then
        Bukkit.getScheduler().runTask(host, () -> {
            Bukkit.getPluginManager().registerEvents(new Listener() {
                @EventHandler
                public void onEnable(PluginEnableEvent e) {
                    if (e.getPlugin().getName().equals(WEAPONS_PLUGIN)) hookWeapons(e.getPlugin());
                }
            }, host);
            Plugin weapons = Bukkit.getPluginManager().getPlugin(WEAPONS_PLUGIN);
            if (weapons != null && weapons.isEnabled()) hookWeapons(weapons);
            else logger().warning(WEAPONS_PLUGIN + " is not enabled; waiting for it");
        });
    }

    @SuppressWarnings("unchecked")
    private void hookWeapons(Plugin weapons) {
        try {
            Class<? extends Event> type = Class.forName(EVENT_CLASS, true, weapons.getClass().getClassLoader())
                    .asSubclass(Event.class);
            if (hook != null) org.bukkit.event.HandlerList.unregisterAll(hook);
            hook = new Listener() { };
            Bukkit.getPluginManager().registerEvent(type, hook, EventPriority.MONITOR, (l, e) -> {
                if (type.isInstance(e)) handle(FxMessage.parse(((Supplier<Map<String, Object>>) e).get()));
            }, host);
            logger().info("Listening to " + WEAPONS_PLUGIN + " effects");
        } catch (ReflectiveOperationException | ClassCastException e) {
            logger().error("Could not hook " + WEAPONS_PLUGIN + " (" + e + "); Bedrock weapon effects are off");
        }
    }

    /** Network thread: tell HEL-Weapons (HELWeapons#bedrockLeave) that this player pressed "leave" on what they sit on. */
    private void leaveSeat(UUID player) {
        if (player == null || host == null) return;
        Bukkit.getScheduler().runTask(host, () -> {
            Plugin weapons = Bukkit.getPluginManager().getPlugin(WEAPONS_PLUGIN);
            if (weapons == null || !weapons.isEnabled()) return;
            try {
                weapons.getClass().getMethod("bedrockLeave", UUID.class).invoke(weapons, player);
            } catch (ReflectiveOperationException e) {
                logger().warning("leave seat not passed on: " + e);
            }
        });
    }

    /** Main thread (Bukkit event). */
    private void handle(FxMessage msg) {
        if (msg == null) return;
        try {
            switch (msg) {
                case FxMessage.Carrier c -> carriers.put(c.uuid(), new Drawn(defs.get(c.entity()), c.scale(), c.variant()));
                case FxMessage.CarrierEnd c -> carriers.remove(c.uuid());
                case FxMessage.Animate a -> animate(a);
                case FxMessage.Particle p -> particle(p);
                case FxMessage.Hud h -> hud(h);
                case FxMessage.Effect e -> effect(e);
                case FxMessage.Hurt h -> hurt(h);
                case FxMessage.Shake s -> shake(s);
                case FxMessage.Unsneak u -> unsneak(u);
                case FxMessage.Variant v -> variant(v);
                case FxMessage.Mark m -> mark(m);
                case FxMessage.Hold h -> hold(h);
                case FxMessage.ShowSneak k -> showSneak(k);
                case FxMessage.Fog f -> fog(f);
                case FxMessage.Fade f -> fade(f);
            }
        } catch (RuntimeException e) {   // a broken effect must never break the swing that fired it
            logger().error("Bedrock effect failed: " + msg + ": " + e);
        }
    }

    private void animate(FxMessage.Animate a) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            // javaUuid() is null while a Bedrock player is still logging in
            GeyserEntity entity = a.target().equals(conn.javaUuid()) ? conn.playerEntity() : conn.entities().byUuid(a.target());
            if (entity == null) continue;
            AnimateEntityPacket packet = new AnimateEntityPacket();
            packet.setAnimation(a.animation());
            packet.setNextState("default");
            packet.setStopExpression(a.stop());
            packet.setStopExpressionVersion(0);
            packet.setController(a.controller());
            packet.setBlendOutTime(a.blend());
            packet.getRuntimeEntityIds().add(entity.geyserId());
            ((GeyserSession) conn).sendUpstreamPacket(packet);
            if (++animations % 200 == 1) logger().info("sent " + a.animation() + " (#" + animations + ") to " + conn.bedrockUsername());
        }
    }

    /** Same packet Geyser sends for a real hit (JavaDamageEventTranslator): EntityEventPacket HURT. */
    private void hurt(FxMessage.Hurt h) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            GeyserEntity entity = h.target().equals(conn.javaUuid()) ? conn.playerEntity() : conn.entities().byUuid(h.target());
            if (entity == null) continue;
            EntityEventPacket packet = new EntityEventPacket();
            packet.setRuntimeEntityId(entity.geyserId());
            packet.setType(EntityEventType.HURT);
            packet.setData(EntityDamageCause.OVERRIDE.ordinal());
            ((GeyserSession) conn).sendUpstreamPacket(packet);
        }
    }

    /** On the player's own network thread, where Geyser reads the crouch button. A new press counts again. */
    private void unsneak(FxMessage.Unsneak u) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!u.target().equals(conn.javaUuid())) continue;
            GeyserSession s = (GeyserSession) conn;
            s.ensureInEventLoop(() -> {
                if (s.isSneaking()) s.stopSneaking(true);
                lockCrouch(s, u.lock());
                // never leave anyone locked, whatever happens on the plugin's side
                if (u.lock()) s.scheduleInEventLoop(() -> lockCrouch(s, false), 25, java.util.concurrent.TimeUnit.SECONDS);
            });
        }
    }

    private static void lockCrouch(GeyserSession s, boolean lock) {
        s.setLockInput(org.geysermc.geyser.input.InputLocksFlag.SNEAK, lock);
        s.setLockInput(org.geysermc.geyser.input.InputLocksFlag.DISMOUNT, lock);
        s.updateInputLocks();
    }

    private void variant(FxMessage.Variant v) {
        Drawn d = carriers.get(v.uuid());
        if (d == null || d.variant == v.value()) return;
        d.variant = v.value();
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (conn.javaUuid() == null) continue;
            ((GeyserSession) conn).ensureInEventLoop(() -> {   // after its spawn, which runs there too
                GeyserEntity e = conn.entities().byUuid(v.uuid());
                if (e != null) e.override(GeyserEntityDataTypes.VARIANT, d.variant);
            });
        }
    }

    /** The mark is nobody else's: Geyser never writes it on a player. Sent like any other metadata. */
    private void mark(FxMessage.Mark m) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (conn.javaUuid() == null) continue;
            ((GeyserSession) conn).ensureInEventLoop(() -> {
                GeyserEntity e = m.target().equals(conn.javaUuid()) ? conn.playerEntity() : conn.entities().byUuid(m.target());
                if (!(e instanceof org.geysermc.geyser.entity.type.Entity entity)) return;
                entity.getMetadata().put(org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.MARK_VARIANT, m.value());
                entity.updateBedrockMetadata();
            });
        }
    }

    private void showSneak(FxMessage.ShowSneak k) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (conn.javaUuid() == null || k.target().equals(conn.javaUuid())) continue;
            ((GeyserSession) conn).ensureInEventLoop(() -> {
                if (!(conn.entities().byUuid(k.target()) instanceof org.geysermc.geyser.entity.type.Entity entity)) return;
                entity.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.SNEAKING, k.on());
                entity.updateBedrockMetadata();
            });
        }
    }

    private void hold(FxMessage.Hold h) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!h.target().equals(conn.javaUuid())) continue;
            GeyserSession s = (GeyserSession) conn;
            int turn = holds.merge(h.target(), 1, Integer::sum);
            s.ensureInEventLoop(() -> {
                lockFeet(s, h.on());
                if (h.on()) s.scheduleInEventLoop(() -> {
                    if (holds.getOrDefault(h.target(), 0) == turn) lockFeet(s, false);
                }, (long) (h.seconds() * 1000), java.util.concurrent.TimeUnit.MILLISECONDS);
            });
        }
    }

    private static void lockFeet(GeyserSession s, boolean lock) {
        s.setLockInput(org.geysermc.geyser.input.InputLocksFlag.LATERAL_MOVEMENT, lock);
        s.setLockInput(org.geysermc.geyser.input.InputLocksFlag.JUMP, lock);
        s.setLockInput(org.geysermc.geyser.input.InputLocksFlag.SNEAK, lock);
        s.updateInputLocks();
    }

    private void fog(FxMessage.Fog f) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!f.target().equals(conn.javaUuid())) continue;
            String before = f.id().isEmpty() ? fogs.remove(f.target()) : fogs.put(f.target(), f.id());
            if (f.id().equals(before)) continue;
            if (before != null) conn.camera().removeFog(before);
            if (!f.id().isEmpty()) conn.camera().sendFog(f.id());
        }
    }

    private void fade(FxMessage.Fade f) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!f.target().equals(conn.javaUuid())) continue;
            conn.camera().sendCameraFade(org.geysermc.geyser.api.bedrock.camera.CameraFade.builder().color(new java.awt.Color(f.rgb()))
                    .fadeInSeconds(f.in()).fadeHoldSeconds(f.hold()).fadeOutSeconds(f.out()).build());
        }
    }

    /** Geyser's public camera API (GeyserConnection#camera, a CameraShakePacket under the hood). */
    private void shake(FxMessage.Shake s) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!s.target().equals(conn.javaUuid())) continue;
            conn.camera().shakeCamera(s.intensity(), s.seconds(), s.rotational()
                    ? org.geysermc.geyser.api.bedrock.camera.CameraShake.ROTATIONAL
                    : org.geysermc.geyser.api.bedrock.camera.CameraShake.POSITIONAL);
        }
    }

    /**
     * The same packet Geyser sends for a real effect (JavaUpdateMobEffectTranslator), only to the player's own client:
     * effects whose icon and name our pack turns into a skill's. The server knows nothing of them, so they do nothing.
     */
    private void effect(FxMessage.Effect e) {
        int id = EffectType.valueOf(e.effect()).getBedrockId();
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!e.target().equals(conn.javaUuid())) continue;
            send(conn, id, MobEffectPacket.Event.REMOVE, 0);   // first: a shorter time doesn't replace a longer one
            if (e.ticks() > 0) send(conn, id, MobEffectPacket.Event.ADD, e.ticks());
            if (++effects % 40 == 1) logger().info("cooldown effect " + e.effect() + ", " + e.ticks() + " ticks (#" + effects + ") to " + conn.bedrockUsername());
        }
    }

    private static void send(GeyserConnection conn, int effect, MobEffectPacket.Event event, int ticks) {
        MobEffectPacket packet = new MobEffectPacket();
        packet.setRuntimeEntityId(conn.playerEntity().geyserId());
        packet.setEvent(event);
        packet.setEffectId(effect);
        packet.setAmplifier(0);
        packet.setDuration(ticks);
        packet.setParticles(true);
        ((GeyserSession) conn).sendUpstreamPacket(packet);
    }

    private void hud(FxMessage.Hud h) {
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (!h.target().equals(conn.javaUuid())) continue;
            TextPacket packet = new TextPacket();   // same fields as GeyserSession#sendJsonUIData
            packet.setPlatformChatId("");
            packet.setSourceName("");
            packet.setXuid("");
            packet.setType(TextPacket.Type.TIP);
            packet.setNeedsTranslation(false);
            packet.setMessage(h.text());
            ((GeyserSession) conn).sendUpstreamPacket(packet);
        }
    }

    private void particle(FxMessage.Particle p) {
        World world = Bukkit.getWorld(p.world());
        if (world == null) return;
        int dim = switch (world.getEnvironment()) {
            case NETHER -> 1;
            case THE_END -> 2;
            default -> 0;
        };
        Vector3f pos = Vector3f.from(p.x(), p.y(), p.z());
        String molang = FxMessage.molangJson(p.vars());
        double r2 = p.range() * p.range();
        for (GeyserConnection conn : GeyserApi.api().onlineConnections()) {
            if (conn.javaUuid() == null) continue;
            if (p.viewer() != null && !p.viewer().equals(conn.javaUuid())) continue;
            if (p.except() != null && p.except().equals(conn.javaUuid())) continue;
            Player viewer = Bukkit.getPlayer(conn.javaUuid());
            if (viewer == null || viewer.getWorld() != world) continue;
            Location v = viewer.getLocation();
            double dx = v.getX() - p.x(), dy = v.getY() - p.y(), dz = v.getZ() - p.z();
            if (dx * dx + dy * dy + dz * dz > r2) continue;
            SpawnParticleEffectPacket packet = new SpawnParticleEffectPacket();
            packet.setDimensionId(dim);
            packet.setUniqueEntityId(-1);
            packet.setPosition(pos);
            packet.setIdentifier(p.id());
            packet.setMolangVariablesJson(Optional.ofNullable(molang));
            ((GeyserSession) conn).sendUpstreamPacket(packet);
            if (++particles % 200 == 1) logger().info("sent " + p.id() + " (#" + particles + ") to " + conn.bedrockUsername());
        }
    }

    /**
     * Netty thread, once per Bedrock viewer. Only reads the map (no Bukkit calls here). A text_display has no default
     * Bedrock definition, so the event arrives already cancelled; ignoreCancelled = true is needed to see it.
     */
    @Subscribe(ignoreCancelled = true)
    public void onSpawn(ServerSpawnEntityEvent event) {
        Drawn drawn = carriers.get(event.uuid());
        if (drawn == null) return;
        CustomEntityDefinition def = drawn.def;
        event.definition(def);
        event.preSpawnConsumer(entity -> {
            // Geyser shows text_display as a scale-0 armor stand: undo that, and keep the hitbox tiny so the slash
            // never catches attack clicks (the geometry's visible_bounds keep it from being culled)
            entity.override(GeyserEntityDataTypes.SCALE, drawn.scale);
            if (drawn.variant != 0) entity.override(GeyserEntityDataTypes.VARIANT, drawn.variant);
            entity.override(GeyserEntityDataTypes.WIDTH, 0.1f);
            entity.override(GeyserEntityDataTypes.HEIGHT, 0.1f);
        });
        if (++swapped % 100 == 1) logger().info("drew " + def.identifier() + " (#" + swapped + ") for " + event.connection().bedrockUsername());
    }
}
