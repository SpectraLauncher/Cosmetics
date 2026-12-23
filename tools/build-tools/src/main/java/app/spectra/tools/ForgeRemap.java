package app.spectra.tools;

import java.nio.file.Path;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;
import net.fabricmc.tinyremapper.TinyUtils;
import net.fabricmc.tinyremapper.extension.mixin.MixinExtension;

/** Reuses the exact per-game SDK and renderer, remapping it to Forge's runtime names. */
public final class ForgeRemap {
    public static void main(String[] args) throws Exception {
        TinyRemapper remapper = TinyRemapper.newRemapper()
            .withMappings(TinyUtils.createTinyMappingProvider(Path.of(args[0]), "named", "srg"))
            .extension(new MixinExtension()).build();
        try (OutputConsumerPath output = new OutputConsumerPath.Builder(Path.of(args[2])).build()) {
            Path input = Path.of(args[1]);
            output.addNonClassFiles(input);
            for (int i = 3; i < args.length; i++) remapper.readClassPath(Path.of(args[i]));
            remapper.readInputs(input);
            remapper.apply(output);
        } finally { remapper.finish(); }
    }
}
