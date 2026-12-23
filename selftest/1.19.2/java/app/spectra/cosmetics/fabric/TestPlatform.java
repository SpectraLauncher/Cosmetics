package app.spectra.cosmetics.fabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.Screenshot;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
final class TestPlatform {
    static boolean ready(Minecraft game) { return game.getOverlay()==null; }
    static net.minecraft.client.gui.screens.Screen screen(Minecraft game) { return game.screen; }
    static void showTitle(Minecraft game) { game.setScreen(new TitleScreen()); }
    static void hideGui(Minecraft game) { game.options.hideGui=true; }
    static void createWorld(Object raw) {
        Minecraft g=(Minecraft)raw;
        RegistryAccess.Writable registries=RegistryAccess.builtinCopy();
        net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes=registries.registryOrThrow(Registry.BIOME_REGISTRY);
        net.minecraft.core.Registry<DimensionType> dimensions=registries.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY);
        net.minecraft.core.Registry<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> noise=registries.registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY);
        WorldGenSettings settings=new WorldGenSettings(1,false,false,WorldGenSettings.withOverworld(dimensions,
            net.minecraft.world.level.levelgen.presets.WorldPresets.createNormalWorldFromPreset(registries,1).dimensions(),new FlatLevelSource(registries.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY),FlatLevelGeneratorSettings.getDefault(biomes,registries.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY)))));
        g.createWorldOpenFlows().createFreshLevel("spectra-selftest-"+System.currentTimeMillis(),new LevelSettings("Spectra test",GameType.CREATIVE,false,
            Difficulty.PEACEFUL,true,new GameRules(),DataPackConfig.DEFAULT),registries,settings);
    }
    static void shot(Minecraft game,String name) { Screenshot.grab(game.gameDirectory,name+".png",game.getMainRenderTarget(),message->{}); }
    static void command(Minecraft game,String command) { game.player.commandUnsigned(command); }

    static void assertBadgeFont(Object raw) {
        Minecraft game = (Minecraft) raw;
        net.minecraft.network.chat.Component name = game.player.getDisplayName();
        int extra = game.font.width((net.minecraft.network.chat.Component) Platform.badgeName(name)) - game.font.width(name);
        int missing = game.font.width("\ue000 ");
        if (extra <= missing) throw new AssertionError("Badge font missing: " + extra + " <= " + missing);
    }
}
