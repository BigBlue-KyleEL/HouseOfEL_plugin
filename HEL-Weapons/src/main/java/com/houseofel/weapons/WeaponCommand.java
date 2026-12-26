package com.houseofel.weapons;

import com.houseofel.weapons.engine.PlayerWeaponState;
import com.houseofel.weapons.engine.WeaponDefinition;
import com.houseofel.weapons.engine.WeaponForm;
import com.houseofel.weapons.engine.WeaponRegistry;
import com.houseofel.weapons.engine.WeaponSettings;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * /hel weapon give &lt;player&gt; &lt;weapon_id&gt;   (console/admin; the one contract Denizen may use)
 * /hel weapon form &lt;normal|eclipse&gt; [player]  (TEST ONLY: plays the transform visuals; real Eclipse Form later)
 * /hel weapon info [player]
 * /hel weapon scythe-show &lt;player&gt; &lt;skill|all&gt; [normal|eclipse]  (plays miriyoku's skills to look at)
 * /hel weapon kyuti-show &lt;player&gt; &lt;skill|all|clip:name|fx:name&gt;  (KyutiCorgi's)
 * /hel weapon nara-show &lt;player&gt; &lt;clip|fx:effect&gt;  (plays one of Narashi's clips or effects to look at)
 * /hel weapon pact &lt;holder&gt; &lt;player|none&gt;  (TEST ONLY: sets the holder's Pact ally; Bedrock players use the menu)
 */
public final class WeaponCommand implements TabExecutor {
    static final String ADMIN = "houseofel.weapons.admin";
    /** Set by HELWeapons once Narashi's kit is up. */
    static NarashiTest narashiTest;
    /** Set by HELWeapons: plays miriyoku's skills for looking at. */
    static ScytheShow scytheShow;
    static KyutiShow kyutiShow;
    /** Narashi's clips and effects to look at: player, name -> what happened. */
    static java.util.function.BiFunction<Player, String, String> naraShow;
    static LeekShow leekShow;
    /** Set by HELWeapons: the shared threat system. */
    static ThreatService threat;
    /** Set by HELWeapons: KyutiCorgi's staff (for /hel weapon kyuti-gauge). */
    static Kyuti kyuti;

    private final WeaponRegistry weapons;
    private final WeaponItems items;
    private final FormService forms;
    private final WeaponSettings settings;
    private final Function<Player, PlayerWeaponState> states;
    private final PactService pact;

    public WeaponCommand(WeaponRegistry weapons, WeaponItems items, FormService forms, WeaponSettings settings,
                         Function<Player, PlayerWeaponState> states, PactService pact) {
        this.pact = pact;
        this.weapons = weapons;
        this.items = items;
        this.forms = forms;
        this.settings = settings;
        this.states = states;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player && !sender.hasPermission(ADMIN)) {
            sender.sendMessage("You don't have permission to use weapon commands.");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "give" -> give(sender, args);
            case "form" -> form(sender, args);
            case "info" -> info(sender, args);
            case "fxtest" -> fxtest(sender, args);
            case "threat" -> {   // /hel weapon threat [player]: who the enemies are looking at
                if (threat == null) { sender.sendMessage("Threat system is off."); return true; }
                var targets = args.length > 1 ? java.util.List.of(Bukkit.getPlayerExact(args[1])) : java.util.List.copyOf(Bukkit.getOnlinePlayers());
                if (targets.isEmpty() || targets.get(0) == null) { sender.sendMessage("Nobody to show."); return true; }
                for (Player t : targets) sender.sendMessage(threat.describe(t));
            }
            case "narashi-test", "duet-test" -> {   // Narashi Duet 2026-12-11: headless code-path checks of the Sunset Bubbler kit
                if (narashiTest != null) narashiTest.run(sender, args);
                else sender.sendMessage("Self-tests are off on this server (debug.self-tests).");
            }
            case "scythe-style" -> {   // /hel weapon scythe-style <voxel|classic>: until the next restart (then config.yml)
                if (args.length < 2 || !List.of("voxel", "classic").contains(args[1].toLowerCase(Locale.ROOT))) {
                    sender.sendMessage("Usage: /hel weapon scythe-style <voxel|classic>");
                    return true;
                }
                HELWeapons.scytheStyle(args[1]);
                int n = 0;
                for (Player p : Bukkit.getOnlinePlayers()) n += items.refreshLooks(p.getInventory()) + items.refreshLooks(p.getEnderChest());
                sender.sendMessage("miriyoku's scythe is now " + args[1].toLowerCase(Locale.ROOT) + " (" + n + " changed)");
            }
            case "scythe-show" -> {   // /hel weapon scythe-show <player> <skill|all> [normal|eclipse]
                Player t = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                String form = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : "normal";
                if (scytheShow == null || t == null || args.length < 3 || !List.of("normal", "eclipse").contains(form)) {
                    sender.sendMessage("Usage: /hel weapon scythe-show <player> <" + (scytheShow == null ? "skill"
                            : String.join("|", scytheShow.names())) + "> [normal|eclipse]");
                    return true;
                }
                sender.sendMessage(scytheShow.play(t, args[2].toLowerCase(Locale.ROOT), form.equals("eclipse")));
            }
            case "nara-show" -> {   // /hel weapon nara-show <player> <clip|fx:effect>
                Player t = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                sender.sendMessage(naraShow == null || t == null || args.length < 3 ? "Usage: /hel weapon nara-show <player> <clip|fx:effect>"
                        : naraShow.apply(t, args[2].toLowerCase(Locale.ROOT)));
            }
            case "leek-show" -> {   // /hel weapon leek-show <player> <skill|all>
                Player t = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                if (leekShow == null || t == null || args.length < 3) {
                    sender.sendMessage("Usage: /hel weapon leek-show <player> <" + (leekShow == null ? "skill" : String.join("|", leekShow.names())) + ">");
                    return true;
                }
                sender.sendMessage(leekShow.play(t, args[2].toLowerCase(Locale.ROOT)));
            }
            case "scythe-test" -> {   // the V2 checks that need players (dev: /heltest spawn first)
                if (narashiTest != null) narashiTest.run(sender, args, "scythe-");
                else sender.sendMessage("Self-tests are off on this server (debug.self-tests).");
            }
            case "kyuti-test" -> {   // KyutiCorgi's staff (Claude Code 2026-12-14): only her parts
                if (narashiTest != null) narashiTest.run(sender, args, "kyuti-");
                else sender.sendMessage("Self-tests are off on this server (debug.self-tests).");
            }
            case "kyuti-show" -> {   // /hel weapon kyuti-show <player> <skill|all|clip:name|fx:name>
                Player t = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                sender.sendMessage(kyutiShow == null || t == null || args.length < 3 ? "Usage: /hel weapon kyuti-show <player> <"
                        + (kyutiShow == null ? "skill" : String.join("|", kyutiShow.names())) + ">" : kyutiShow.play(t, args[2].toLowerCase(Locale.ROOT)));
                return true;
            }
            case "kyuti-gauge" -> {   // /hel weapon kyuti-gauge <player> <0-100>: set the Wind Gauge (testing)
                Player t = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                if (kyuti == null || t == null || args.length < 3) {
                    sender.sendMessage("Usage: /hel weapon kyuti-gauge <player> <0-100>");
                    return true;
                }
                try {
                    kyuti.gauge(t).set(Double.parseDouble(args[2]));
                    sender.sendMessage(t.getName() + "'s Wind Gauge: " + kyuti.gauge(t).shown());
                } catch (NumberFormatException e) {
                    sender.sendMessage("Not a number: " + args[2]);
                }
            }
            case "pact" -> pact(sender, args);
            default -> sender.sendMessage("Usage: /hel weapon give <player> <weapon_id> | form <normal|eclipse> [player] | info [player] | fxtest [player] | pact <holder> <player|none> | scythe-show <player> <skill|all> [normal|eclipse]");
        }
        return true;
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("Usage: /hel weapon give <player> <weapon_id> [form]");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("Player " + args[1] + " is not online.");
            return;
        }
        Optional<WeaponDefinition> weapon = weapons.get(args[2].toLowerCase(Locale.ROOT));
        if (weapon.isEmpty()) {
            sender.sendMessage("Unknown weapon " + args[2] + ". Known: " + weapons.all().stream().map(WeaponDefinition::id).toList());
            return;
        }
        // optional form (Kyle 2026-12-11: an Eclipse scythe as its own item for testing, no typing on mobile)
        WeaponForm form = weapon.get().defaultForm();
        if (args.length >= 4) {
            Optional<WeaponForm> f = weapon.get().form(args[3].toLowerCase(Locale.ROOT));
            if (f.isEmpty()) {
                sender.sendMessage(weapon.get().id() + " has no form " + args[3] + ".");
                return;
            }
            form = f.get();
        }
        // like the form command: an Eclipse weapon comes with full Umbra, or the empty bar would turn it back at once
        if (form.id().equals("eclipse")) states.apply(target).umbra.set(settings.umbraMax, settings.umbraMax);
        var leftover = target.getInventory().addItem(items.create(weapon.get(), form));
        leftover.values().forEach(s -> target.getWorld().dropItemNaturally(target.getLocation(), s));
        sender.sendMessage("Gave " + weapon.get().displayName() + " (" + weapon.get().id() + ", " + form.id() + ") to "
                + target.getName() + ".");
    }

    private Player targetOf(CommandSender sender, String[] args, int index) {
        if (args.length > index) return Bukkit.getPlayerExact(args[index]);
        return sender instanceof Player p ? p : null;
    }

    private void form(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("Usage: /hel weapon form <normal|eclipse> [player]  (test only)");
            return;
        }
        Player p = targetOf(sender, args, 2);
        if (p == null) {
            sender.sendMessage("Name an online player.");
            return;
        }
        var held = items.held(p);
        if (held.isEmpty()) {
            sender.sendMessage(p.getName() + " is not holding a House of EL weapon.");
            return;
        }
        Optional<WeaponForm> form = held.get().weapon().form(args[1].toLowerCase(Locale.ROOT));
        if (form.isEmpty()) {
            sender.sendMessage("This weapon has no form " + args[1] + ".");
            return;
        }
        if (held.get().isForm(form.get().id())) {
            sender.sendMessage("Already in " + form.get().id() + " form.");
            return;
        }
        // test shortcut: forcing Eclipse fills Umbra so the form lasts (it drains, and empty Umbra ends it)
        if (form.get().id().equals("eclipse")) states.apply(p).umbra.set(settings.umbraMax, settings.umbraMax);
        forms.switchHeld(p, form.get().id(), "test command by " + sender.getName());
        sender.sendMessage(p.getName() + "'s weapon -> " + form.get().id() + " (test command).");
    }

    /**
     * Diagnostic (2026-11-05, Kyle: no particle effects on Bedrock, not even hit sparks): plays three particles 2 blocks
     * in front of a Bedrock player, 3 s apart, each announced in chat - a vanilla one, the old spike pack's transform
     * burst and HEL-Weapons' own. Which ones show tells whether sending, our pack, or both are the problem.
     */
    private void fxtest(CommandSender sender, String[] args) {
        Player p = targetOf(sender, args, 1);
        if (p == null) {
            sender.sendMessage("Name an online player.");
            return;
        }
        String[][] tests = {
                {"1/3 vanilla flame (minecraft:basic_flame_particle)", "minecraft:basic_flame_particle"},
                {"2/3 old spike burst (hel_eclipse_fx:srv_tf_burst)", "hel_eclipse_fx:srv_tf_burst"},
                {"3/3 HEL-Weapons burst (hel_weapons:veil_burst)", "hel_weapons:veil_burst"}};
        var plugin = Bukkit.getPluginManager().getPlugin("HEL-Weapons");
        for (int i = 0; i < tests.length; i++) {
            String[] test = tests[i];
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                var eye = p.getEyeLocation();
                var at = eye.clone().add(eye.getDirection().setY(0).normalize().multiply(2));
                p.sendMessage("[fxtest] " + test[0]);
                for (int k = 0; k < 5; k++) {   // a few sends so a brief effect is hard to miss
                    Bukkit.getScheduler().runTaskLater(plugin,
                            () -> com.houseofel.weapons.fx.BedrockFx.particle(at, test[1], 48), k * 4L);
                }
                plugin.getLogger().info("[fxtest] " + p.getName() + ": " + test[1] + " at " + at.toVector());
            }, i * 60L);
        }
        sender.sendMessage("Particle test running for " + p.getName() + " (about 9 s).");
    }

    /** TEST ONLY: /hel weapon pact &lt;holder&gt; &lt;player|none&gt;. The ally may be offline (the bind waits for them). */
    private void pact(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("Usage: /hel weapon pact <holder> <player|none>  (test only)");
            return;
        }
        Player holder = Bukkit.getPlayerExact(args[1]);
        if (holder == null) {
            sender.sendMessage("Player " + args[1] + " is not online.");
            return;
        }
        java.util.UUID ally = null;
        if (!args[2].equalsIgnoreCase("none")) {
            Player online = Bukkit.getPlayerExact(args[2]);
            if (online != null) ally = online.getUniqueId();
            else {
                var off = Bukkit.getOfflinePlayerIfCached(args[2]);
                if (off == null) {
                    sender.sendMessage("Unknown player " + args[2] + " (never seen on this server).");
                    return;
                }
                ally = off.getUniqueId();
            }
            if (ally.equals(holder.getUniqueId())) {
                sender.sendMessage("A Pact can't bind its own holder.");
                return;
            }
        }
        boolean changed = pact.bind(holder, ally, "command by " + sender.getName());
        sender.sendMessage((changed ? "" : "(unchanged) ") + holder.getName() + " - " + pact.describe(holder) + " (test command).");
    }

    private void info(CommandSender sender, String[] args) {
        Player p = targetOf(sender, args, 1);
        if (p == null) {
            sender.sendMessage("Name an online player.");
            return;
        }
        var held = items.held(p);
        sender.sendMessage(p.getName() + ": " + held.map(h -> h.weapon().id() + " / " + h.form().id()).orElse("no weapon in hand")
                + ", Umbra " + states.apply(p).umbra.shown() + "/" + settings.umbraMax + ", " + pact.describe(p));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (sender instanceof Player && !sender.hasPermission(ADMIN)) return List.of();
        List<String> out = new ArrayList<>();
        if (args.length <= 1) out.addAll(List.of("give", "form", "info", "fxtest", "pact", "narashi-test", "duet-test", "kyuti-test", "kyuti-gauge", "threat", "scythe-style", "scythe-show", "scythe-test", "leek-show", "kyuti-show"));
        else if (args[0].equalsIgnoreCase("leek-show") && args.length == 3 && leekShow != null) out.addAll(leekShow.names());
        else if ((args[0].equalsIgnoreCase("scythe-show") || args[0].equalsIgnoreCase("leek-show") || args[0].equalsIgnoreCase("kyuti-show")) && args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        else if (args[0].equalsIgnoreCase("scythe-show") && args.length == 3 && scytheShow != null) out.addAll(scytheShow.names());
        else if (args[0].equalsIgnoreCase("kyuti-show") && args.length == 3 && kyutiShow != null) out.addAll(kyutiShow.names());
        else if (args[0].equalsIgnoreCase("scythe-show") && args.length == 4) out.addAll(List.of("normal", "eclipse"));
        else if (args[0].equalsIgnoreCase("pact") && args.length == 3) {
            out.add("none");
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (args[0].equalsIgnoreCase("pact") && args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        else if (args[0].equalsIgnoreCase("give") && args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        else if (args[0].equalsIgnoreCase("give") && args.length == 3) weapons.all().forEach(w -> out.add(w.id()));
        else if (args[0].equalsIgnoreCase("give") && args.length == 4) out.addAll(List.of("normal", "eclipse"));
        else if (args[0].equalsIgnoreCase("form") && args.length == 2) out.addAll(List.of("normal", "eclipse"));
        else if (args.length == 3 || (args[0].equalsIgnoreCase("info") && args.length == 2)) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(last)).toList();
    }
}
