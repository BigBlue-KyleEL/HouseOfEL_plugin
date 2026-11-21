// Dumps, for every vanilla block, its class chain (simple names, most specific first) and its property names, so
// tools/holoprint/make_shape_props.py can expand rules written per vanilla block class ("StairBlock") into block ids.
// Run with run_dump.py (same vanilla server classpath as DumpStateTransforms) -> block-classes-26.3.json:
//   {"version": "26.3", "blocks": {"minecraft:oak_stairs": {"classes": ["StairBlock", "Block", ...],
//                                                         "properties": ["facing", "half", "shape", "waterlogged"]}}}
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class DumpBlockClasses {

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        StringBuilder out = new StringBuilder("{\"version\": \"" + SharedConstants.getCurrentVersion().name() + "\", \"blocks\": {");
        boolean first = true;
        for (Block block : BuiltInRegistries.BLOCK) {
            List<String> classes = new ArrayList<>();
            for (Class<?> c = block.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                classes.add(c.getSimpleName());
            }
            List<String> props = block.getStateDefinition().getProperties().stream().map(Property::getName).sorted().toList();
            out.append(first ? "\n" : ",\n").append(q(BuiltInRegistries.BLOCK.getKey(block).toString()))
                    .append(": {\"classes\": [").append(classes.stream().map(DumpBlockClasses::q).collect(Collectors.joining(", ")))
                    .append("], \"properties\": [").append(props.stream().map(DumpBlockClasses::q).collect(Collectors.joining(", ")))
                    .append("]}");
            first = false;
        }
        out.append("\n}}\n");
        Files.writeString(Path.of(args[0]), out, StandardCharsets.UTF_8);
        System.out.println("block classes -> " + args[0]);
    }

    static String q(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
