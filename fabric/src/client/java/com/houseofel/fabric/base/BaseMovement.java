package com.houseofel.fabric.base;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.Animation;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Kyle's own way of standing, walking, running and everything else without a weapon clip, with knees and elbows (0.5.0),
 * and its switch: config/houseofel_movement.json or /hoel movement on|off. Off = everything moves as in 0.4.6.
 * Needs the mod Bendable Cuboids for the knees; without it this stays off too.
 */
public final class BaseMovement {
    static final Logger LOG = LoggerFactory.getLogger("houseofel");
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("houseofel_movement.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final boolean KNEES = FabricLoader.getInstance().isModLoaded("bendable_cuboids");

    private static final class Values {
        boolean baseMovement = true;
    }

    private static Values values = new Values();
    private static boolean ready;
    /** The library's own map of clips, and what our clips looked like in it. */
    private static Map<Identifier, Animation> library = Map.of();
    private static final Map<Identifier, Animation> PLAIN = new HashMap<>();
    private static final Set<String> TOLD = new HashSet<>();

    private BaseMovement() {
    }

    public static boolean on() {
        return ready && values.baseMovement;
    }

    /** The leg file is there and there are knees to bend: the clips get theirs, whatever the switch says. */
    public static boolean ready() {
        return ready;
    }

    /** Before anything else of the weapons: they read the leg file too. */
    public static void init() {
        try {
            if (Files.exists(FILE)) {
                Values v = GSON.fromJson(Files.readString(FILE), Values.class);
                if (v != null) values = v;
            } else {
                save();
            }
        } catch (Exception e) {
            LOG.warn("houseofel_movement.json not read, base movement stays on", e);
        }
        try (InputStream in = BaseMovement.class.getResourceAsStream("/assets/houseofel/base_movement.bin")) {
            BaseTables.load(in);
            ready = KNEES;
            if (!KNEES) LOG.warn("Bendable Cuboids is not installed: players move the old way, without knees");
        } catch (Exception e) {
            LOG.error("Base movement not loaded, players move the old way", e);
        }
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(BaseLayer.LAYER, 1000, BaseLayer::new);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!on() || mc.level == null) return;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof Avatar a) {
                    BaseLayer l = BaseLayer.of(a);
                    if (l != null) l.tick();
                }
            }
            BoatOars.tick();
        });
    }

    public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        return ClientCommands.literal("movement").then(ClientCommands.literal("on").executes(s -> set(s.getSource(), true)))
                .then(ClientCommands.literal("off").executes(s -> set(s.getSource(), false)));
    }

    private static int set(FabricClientCommandSource source, boolean on) {
        if (on && !ready) {
            source.sendError(Component.literal("The new movement needs the mod Bendable Cuboids."));
            return 0;
        }
        values.baseMovement = on;
        clips();
        save();
        source.sendFeedback(Component.literal("Player movement: " + (on ? "House of EL (knees and elbows)" : "Minecraft's own")));
        return 1;
    }

    private static void save() {
        try {
            Files.writeString(FILE, GSON.toJson(values));
        } catch (Exception e) {
            LOG.warn("houseofel_movement.json not written", e);
        }
    }

    // ---- the weapon clips
    /** The library has read all clips anew. */
    public static void loaded(Map<Identifier, Animation> all) {
        library = all;
        PLAIN.clear();
        PLAIN.putAll(all);
        clips();
    }

    private static void clips() {
        for (Map.Entry<Identifier, Animation> e : PLAIN.entrySet()) {
            Animation a = e.getValue();
            Identifier id = e.getKey();
            // other mods' clips only get straight elbows where they say nothing about them
            if (on()) a = ClipLegs.knees(a, id.getNamespace().equals("houseofel") ? id.getPath() : "", BaseMovement::missing);
            library.put(id, a);
        }
    }

    /** A clip the leg file does not know or that has another length: said once. */
    public static void missing(String clip) {
        if (TOLD.add(clip)) LOG.warn("No knees for the clip {} (not in weapon-legs.json, or another length): it keeps its own legs", clip);
    }

    /** The clip as the library has it now. */
    public static Animation clip(Identifier id) {
        return PlayerAnimResources.getAnimation(id);
    }
}
