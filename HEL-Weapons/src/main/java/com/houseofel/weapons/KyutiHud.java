package com.houseofel.weapons;

import com.houseofel.weapons.engine.KyutiRules;
import com.houseofel.weapons.fx.BedrockFx;
import com.houseofel.weapons.fx.ClientChannel;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Her HUD while she holds the staff (like the Umbra bar, Kyle 2026-11-05):
 * <ul>
 *   <li>Bedrock: hidden tips read by the pack (ui/hel_weapons/kyuti_hud.json): {@code helwind:} + the Wind Gauge code
 *       (shown as a bar of wind shards above the hunger bar; "x" hides it and her skill buttons when the staff is put
 *       away) and {@code helkw7/8/9:} + each button's cooldown digit. Sent on change and re-sent every second
 *       (Bedrock brings back older tips once the latest times out);</li>
 *   <li>Java with the client mod: the bar over houseofel:weapon op 8 (a mod build that knows it draws wind shards;
 *       older mods ignore unknown ops), and while {@code java-text-fallback} is on also the text below;</li>
 *   <li>anyone else: "Wind 45 / 100" on the action bar, with the skills' seconds left (Java has no drawn buttons).</li>
 * </ul>
 */
public final class KyutiHud implements Listener {
    public static final byte OP_GAUGE = 8;
    private static final TextColor COLOR = TextColor.color(0x6ED6CE);

    public record Settings(boolean bedrockHud, boolean javaModBar, boolean javaTextFallback, long hiddenResendMs) {
        static Settings from(ConfigurationSection c) {
            if (c == null) c = new MemoryConfiguration();
            return new Settings(c.getBoolean("bedrock-hud", true), c.getBoolean("java-mod-bar", true),
                    c.getBoolean("java-text-fallback", true), c.getLong("hidden-resend-ms", 4000));
        }
    }

    private final Kyuti kit;
    private final Settings s;
    private final PlatformService platforms;
    private final ClientChannel channel;
    private KyutiSkillBar bar;
    private Predicate<Player> eyeRunning = p -> false;
    private final Map<UUID, String> sent = new HashMap<>();
    private final Map<UUID, Long> hiddenAt = new HashMap<>();
    private long ticks;

    public KyutiHud(Kyuti kit, Settings settings, PlatformService platforms, ClientChannel channel) {
        this.kit = kit;
        this.s = settings;
        this.platforms = platforms;
        this.channel = channel;
        Bukkit.getScheduler().runTaskTimer(kit.plugin(), this::tick, 2L, 2L);
    }

    public void skillBar(KyutiSkillBar bar) {
        this.bar = bar;
    }

    public void eyeRunning(Predicate<Player> eye) {
        this.eyeRunning = eye;
    }

    private void tick() {
        ticks += 2;
        long now = System.currentTimeMillis();
        boolean second = ticks % 20 == 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean holds = kit.holdsStaff(p);
            KyutiRules.Gauge g = kit.gauge(p);
            boolean eye = holds && eyeRunning.test(p);
            if (platforms.isBedrock(p)) {
                if (!s.bedrockHud()) continue;
                String code = holds ? KyutiRules.gaugeCode(g.value(), g.max(), eye) : "x";
                String before = sent.put(p.getUniqueId(), code);
                if (!holds && before != null && !before.equals(code)) hiddenAt.put(p.getUniqueId(), now);
                Long hid = hiddenAt.get(p.getUniqueId());
                boolean heartbeat = second && (holds || (hid != null && now - hid < s.hiddenResendMs()));
                if ((!code.equals(before) && (holds || before != null)) || heartbeat) {
                    BedrockFx.hudText(p, KyutiRules.GAUGE_PREFIX + code);
                }
                if (holds && bar != null) {
                    for (int i = 0; i < KyutiSkillBar.BUTTONS; i++) {
                        String c = KyutiRules.skillCode(i, bar.remainingMs(p, i));
                        String key = p.getUniqueId() + ":" + i;
                        String was = sent.put(UUID.nameUUIDFromBytes(key.getBytes()), c);
                        if (!c.equals(was) || second) BedrockFx.hudText(p, KyutiRules.SKILL_PREFIX[i] + c);
                    }
                }
                continue;
            }
            boolean mod = ClientChannel.hasMod(p);
            if (mod && s.javaModBar()) {
                String key = holds ? g.shown() + "|" + eye : "hidden";
                if (!key.equals(sent.put(p.getUniqueId(), key)) || (holds && second)) {
                    channel.send(p, gaugeBytes((float) g.value(), holds ? (float) g.max() : 0, eye));
                }
            }
            if (holds && second && (!mod || s.javaTextFallback())) p.sendActionBar(text(p, g, eye));
        }
    }

    private Component text(Player p, KyutiRules.Gauge g, boolean eye) {
        StringBuilder sb = new StringBuilder(eye ? "Eye of the Storm" : "Wind " + g.shown() + " / " + (int) g.max());
        if (bar != null) {
            for (int i = 0; i < KyutiSkillBar.BUTTONS; i++) {
                if (!bar.bound(i)) continue;
                long left = bar.remainingMs(p, i);
                sb.append("  ·  ").append(bar.name(i)).append(left > 0 ? " " + ((left + 999) / 1000) + "s" : " ready");
            }
        }
        return Component.text(sb.toString(), COLOR);
    }

    /** houseofel:weapon op 8: value, max (0 = hide), eye flag. */
    public static byte[] gaugeBytes(float value, float max, boolean eye) {
        return java.nio.ByteBuffer.allocate(10).put(OP_GAUGE).putFloat(value).putFloat(max).put((byte) (eye ? 1 : 0)).array();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        sent.remove(id);
        hiddenAt.remove(id);
        for (int i = 0; i < KyutiSkillBar.BUTTONS; i++) sent.remove(UUID.nameUUIDFromBytes((id + ":" + i).getBytes()));
    }
}
