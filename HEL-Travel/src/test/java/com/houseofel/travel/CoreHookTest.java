package com.houseofel.travel;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live runs an older HEL-Core without registerSubcommand. HEL-Travel must load on it, so no HEL-Travel class may
 * hold a hard (linked) reference to HEL-Core or its registry methods: only the reflective {@link CoreHook}.
 */
class CoreHookTest {

    // ------------------------------------------------------------ bytecode: no hard reference

    @Test void noHelTravelClassLinksToHelCoreOrItsRegistry() throws Exception {
        List<Path> classes = travelClasses();
        assertTrue(classes.stream().anyMatch(p -> p.getFileName().toString().equals("HELTravel.class")),
                "HELTravel.class found among " + classes.size() + " classes");
        for (Path c : classes) {
            ConstantPool cp = ConstantPool.read(c);
            for (String cls : cp.classRefs) {
                assertFalse(cls.startsWith("com/houseofel/core/"), c.getFileName() + " references class " + cls);
            }
            for (String m : cp.methodRefNames) {
                assertFalse(m.equals("registerSubcommand") || m.equals("unregisterSubcommand"),
                        c.getFileName() + " has a linked call to " + m);
            }
            for (String d : cp.descriptors) {
                assertFalse(d.contains("Lcom/houseofel/core/"), c.getFileName() + " uses a HEL-Core type: " + d);
            }
        }
    }

    @Test void helCoreIsNotEvenOnTheClasspath() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.houseofel.core.HELCore"));
    }

    @Test void pluginYmlNoLongerHardDependsOnHelCore() throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("plugin.yml")) {
            assertNotNull(in);
            String yml = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertFalse(yml.lines().anyMatch(l -> l.startsWith("depend:")), "no hard depend");
            assertTrue(yml.contains("softdepend: [HEL-Core"));
            assertTrue(yml.contains("heltravel:"));
            assertTrue(yml.contains("houseofel.admin:"), "node still declared");
            // a command-level permission makes Paper hide /heltravel from the console ("Unknown command")
            assertFalse(yml.lines().anyMatch(l -> l.trim().startsWith("permission:")), "no command permission");
        }
    }

    @Test void consoleMayAlwaysUseTheCommandPlayersNeedTheNode() {
        CommandSender console = sender(CommandSender.class, false);
        assertTrue(TravelCommand.allowed(console), "console/RCON without any node");
        assertFalse(TravelCommand.allowed(sender(org.bukkit.entity.Player.class, false)));
        assertTrue(TravelCommand.allowed(sender(org.bukkit.entity.Player.class, true)));
    }

    @Test void noHelTravelClassLinksToGeyserOrFloodgate() throws Exception {
        for (Path c : travelClasses()) {
            for (String cls : ConstantPool.read(c).classRefs) {
                assertFalse(cls.startsWith("org/geysermc/"), c.getFileName() + " references class " + cls);
            }
        }
    }

    /** A CommandSender (or Player) whose hasPermission answers {@code has}; nothing else is used. */
    private static <T extends CommandSender> T sender(Class<T> type, boolean has) {
        Object proxy = java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, m, args) -> switch (m.getName()) {
                    case "hasPermission" -> has;
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    case "toString" -> type.getSimpleName();
                    default -> throw new UnsupportedOperationException(m.getName());
                });
        return type.cast(proxy);
    }

    // ------------------------------------------------------------ reflective behaviour

    /** Stands in for the old live HEL-Core: no registry. */
    public static final class OldCore {}

    /** Stands in for a new HEL-Core. */
    public static final class NewCore {
        final Map<String, TabExecutor> subs = new HashMap<>();
        public void registerSubcommand(String name, TabExecutor e) { subs.put(name, e); }
        public void unregisterSubcommand(String name) { subs.remove(name); }
    }

    /** A registry that blows up (any runtime failure must be swallowed). */
    public static final class BrokenCore {
        public void registerSubcommand(String name, TabExecutor e) { throw new IllegalStateException("boom"); }
        public void unregisterSubcommand(String name) { throw new LinkageError("gone"); }
    }

    private static final TabExecutor EXEC = new TabExecutor() {
        @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) { return true; }
        @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) { return List.of(); }
    };

    @Test void oldCoreWithoutRegistryIsSkippedQuietly() {
        assertFalse(CoreHook.register(new OldCore(), "travel", EXEC, null));
        assertFalse(CoreHook.unregister(new OldCore(), "travel", null));
        assertFalse(CoreHook.register(null, "travel", EXEC, null));
    }

    @Test void newCoreGetsTheSubcommandAndLosesItAgain() {
        NewCore core = new NewCore();
        assertTrue(CoreHook.register(core, "travel", EXEC, null));
        assertEquals(EXEC, core.subs.get("travel"));
        assertTrue(CoreHook.unregister(core, "travel", null));
        assertTrue(core.subs.isEmpty());
    }

    @Test void failingRegistryNeverThrows() {
        assertFalse(CoreHook.register(new BrokenCore(), "travel", EXEC, null));
        assertFalse(CoreHook.unregister(new BrokenCore(), "travel", null));
    }

    // ------------------------------------------------------------ helpers

    private static List<Path> travelClasses() throws URISyntaxException, IOException {
        Path root = Path.of(HELTravel.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path pkg = root.resolve("com/houseofel/travel");
        List<Path> out = new ArrayList<>();
        try (var s = Files.walk(pkg)) {
            s.filter(p -> p.toString().endsWith(".class")).forEach(out::add);
        }
        return out;
    }

    /** Minimal class-file constant pool reader: class refs, linked method names, and descriptors. */
    private static final class ConstantPool {
        final List<String> classRefs = new ArrayList<>();
        final List<String> methodRefNames = new ArrayList<>();
        final List<String> descriptors = new ArrayList<>();

        static ConstantPool read(Path file) throws IOException {
            try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
                if (in.readInt() != 0xCAFEBABE) throw new IOException("not a class file: " + file);
                in.readUnsignedShort();
                in.readUnsignedShort();
                int n = in.readUnsignedShort();
                String[] utf = new String[n];
                int[] tag = new int[n];
                int[] a = new int[n];
                int[] b = new int[n];
                for (int i = 1; i < n; i++) {
                    tag[i] = in.readUnsignedByte();
                    switch (tag[i]) {
                        case 1 -> utf[i] = in.readUTF();
                        case 3, 4 -> in.readInt();
                        case 5, 6 -> { in.readLong(); i++; }
                        case 7, 8, 16, 19, 20 -> a[i] = in.readUnsignedShort();
                        case 9, 10, 11, 12, 17, 18 -> { a[i] = in.readUnsignedShort(); b[i] = in.readUnsignedShort(); }
                        case 15 -> { in.readUnsignedByte(); a[i] = in.readUnsignedShort(); }
                        default -> throw new IOException("unknown constant tag " + tag[i] + " in " + file);
                    }
                }
                ConstantPool cp = new ConstantPool();
                for (int i = 1; i < n; i++) {
                    if (tag[i] == 7) cp.classRefs.add(utf[a[i]]);
                    if (tag[i] == 9 || tag[i] == 10 || tag[i] == 11) {
                        int nat = b[i];
                        cp.methodRefNames.add(utf[a[nat]]);
                    }
                    if (tag[i] == 12 || tag[i] == 16) cp.descriptors.add(utf[tag[i] == 12 ? b[i] : a[i]]);
                }
                return cp;
            }
        }
    }
}
