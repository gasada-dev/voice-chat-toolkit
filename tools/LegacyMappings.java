import java.nio.file.*;
import net.fabricmc.mappingio.*;
import net.fabricmc.mappingio.adapter.MappingSourceNsSwitch;
import net.fabricmc.mappingio.format.MappingFormat;
import net.fabricmc.mappingio.format.proguard.ProGuardFileReader;
import net.fabricmc.mappingio.tree.MemoryMappingTree;

class LegacyMappings {
    public static void main(String[] args) throws Exception {
        var tree = new MemoryMappingTree();
        MappingReader.read(Path.of(args[0]), tree);
        try (var input = Files.newBufferedReader(Path.of(args[1]))) {
            ProGuardFileReader.read(input, "named", "official", new MappingSourceNsSwitch(tree, "official"));
        }
        try (var output = MappingWriter.create(Path.of(args[2]), MappingFormat.TINY_2_FILE)) {
            tree.accept(output);
        }
    }
}
