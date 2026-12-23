package app.spectra.cosmetics.fabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
final class TestPlatform {
    static boolean ready(Minecraft game) { return game.getOverlay() == null; }
    static net.minecraft.client.gui.screens.Screen screen(Minecraft game) { return game.screen; }
    static void showTitle(Minecraft game) { game.setScreen(new net.minecraft.client.gui.screens.TitleScreen()); }
    static void hideGui(Minecraft game) { game.options.hideGui = true; }
    static void createWorld(Minecraft game) {
        game.options.renderDistance().set(4);
        game.createWorldOpenFlows().createFreshLevel("spectra-selftest-" + System.currentTimeMillis(),
                    new LevelSettings("selftest", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                            new GameRules(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS), WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false),
                    access -> access.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), null);
    }
    static void shot(Minecraft game, String name) { Screenshot.grab(game.gameDirectory, name + ".png", game.getMainRenderTarget(), 1, message -> {}); }
    static void command(Minecraft game,String command) { game.player.connection.sendCommand(command); }

    static void assertBadgeFont(Object raw) {
        Minecraft game = (Minecraft) raw;
        net.minecraft.network.chat.Component name = game.player.getDisplayName();
        int extra = game.font.width((net.minecraft.network.chat.Component) Platform.badgeName(name)) - game.font.width(name);
        int missing = game.font.width("\ue000 ");
        if (extra <= missing) throw new AssertionError("Badge font missing: " + extra + " <= " + missing);
    }
}
