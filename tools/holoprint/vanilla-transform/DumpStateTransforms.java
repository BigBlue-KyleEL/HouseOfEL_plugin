// Dumps what vanilla Minecraft's BlockState.rotate / BlockState.mirror do to every block state, as the ground truth
// for tools/holoprint/state_transform.py (test_state_transform.py checks every state against this file).
//
// Run (PowerShell, from Plugin-Source; JDK 25; uses the same vanilla server jar + libraries as the block report):
//   python tools/holoprint/vanilla-transform/run_dump.py
// which compiles and runs this with the classpath of
//   D:\Projects\House of EL\tools\holoprint-headless\gen26.3 (versions/26.3/server-26.3.jar + libraries/**)
// and writes tools/holoprint/vanilla-transform/transforms-26.3.json.gz:
//   {"version": "26.3", "states": N, "changed": {"<state>": {"CLOCKWISE_90": "<state>", ..., "LEFT_RIGHT": "<state>"}}}
// Only transforms that change the state are listed. State strings are "id[prop=value,...]" with props sorted by name.
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.GZIPOutputStream;

public class DumpStateTransforms {

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Path out = Path.of(args[0]);
        int states = 0;
        int changed = 0;
        try (Writer w = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(out)), StandardCharsets.UTF_8)) {
            w.write("{\"version\": \"" + SharedConstants.getCurrentVersion().name() + "\", \"changed\": {");
            boolean first = true;
            for (Block block : BuiltInRegistries.BLOCK) {
                for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                    states++;
                    List<String> parts = new ArrayList<>();
                    for (Rotation r : new Rotation[]{Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90}) {
                        BlockState t = s.rotate(r);
                        if (t != s) {
                            parts.add(q(r.name()) + ": " + q(key(t)));
                        }
                    }
                    for (Mirror m : new Mirror[]{Mirror.LEFT_RIGHT, Mirror.FRONT_BACK}) {
                        BlockState t = s.mirror(m);
                        if (t != s) {
                            parts.add(q(m.name()) + ": " + q(key(t)));
                        }
                    }
                    if (!parts.isEmpty()) {
                        w.write((first ? "\n" : ",\n") + q(key(s)) + ": {" + String.join(", ", parts) + "}");
                        first = false;
                        changed++;
                    }
                }
            }
            w.write("\n}, \"states\": " + states + "}\n");
        }
        System.out.println("states " + states + ", changed by some transform " + changed + " -> " + out);
    }

    static String key(BlockState s) {
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
        List<Property<?>> props = new ArrayList<>(s.getProperties());
        if (props.isEmpty()) {
            return id;
        }
        props.sort(Comparator.comparing(Property::getName));
        StringBuilder b = new StringBuilder(id).append('[');
        for (int i = 0; i < props.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            b.append(props.get(i).getName()).append('=').append(value(s, props.get(i)));
        }
        return b.append(']').toString();
    }

    private static <T extends Comparable<T>> String value(BlockState s, Property<T> p) {
        return p.getName(s.getValue(p));
    }

    static String q(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
