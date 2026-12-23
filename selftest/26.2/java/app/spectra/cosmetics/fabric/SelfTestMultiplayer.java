package app.spectra.cosmetics.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.level.GameType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Exercises the production client against a separate scoped wardrobe API. */
public final class SelfTestMultiplayer {
    private static boolean started, published, complete;
    private static int together;
    private static int phase;
    private static int stable;
    private static final boolean HOST = "host".equals(System.getProperty("spectra.cosmetics.selftest.role"));
    private static final int PORT = Integer.getInteger("spectra.cosmetics.selftest.port");

    public static void tick(Object instance) throws Exception {
        Minecraft game = (Minecraft) instance;
        if (complete) return;
        if (!started && !TestPlatform.ready(game)) return;
        if (!started && TestPlatform.screen(game) != null && !(TestPlatform.screen(game) instanceof TitleScreen)) {
            TestPlatform.showTitle(game); return;
        }
        if (!started && TestPlatform.screen(game) instanceof TitleScreen) {
            started = true;
            game.options.pauseOnLostFocus = false;
            if (game.gui.hud.isHidden()) game.gui.hud.toggle();
            game.options.renderDistance().set(4);
            if (HOST) TestPlatform.createWorld(game);
            else ConnectScreen.startConnecting(new TitleScreen(), game, ServerAddress.parseString("127.0.0.1:" + PORT),
                new ServerData("Spectra local test", "127.0.0.1:" + PORT, ServerData.Type.LAN), false, null);
            return;
        }
        if (game.player == null || game.level == null) return;
        game.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (HOST && !published) {
            game.getSingleplayerServer().setUsesAuthentication(false);
            if (!game.getSingleplayerServer().publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, GameType.CREATIVE, true, PORT)) throw new AssertionError("LAN publish failed");
            published = true;
            Files.write(game.gameDirectory.toPath().resolve("multiplayer-ready"), "ready".getBytes(StandardCharsets.UTF_8));
        }
        if (game.level.players().size() < 2) { together = 0; return; }
        ++together;
        if (HOST && together == 20) {
            TestPlatform.command(game, "tp SpectraHost 0 -60 0 0 0");
            TestPlatform.command(game, "tp SpectraGuest 0 -60 4 180 0");
            TestPlatform.command(game, "time set 1000");
            TestPlatform.command(game, "weather clear");
        }
        if (together < 100 || Nameplate.decorated() == 0) return;
        java.nio.file.Path directory = game.gameDirectory.toPath();
        String suffix = phase == 0 ? "initial" : phase == 1 ? "live" : "proof";
        if (Files.exists(directory.resolve("multiplayer-" + suffix + ".json"))) {
            if (!Files.exists(directory.getParent().resolve(HOST ? "guest" : "host").resolve("multiplayer-" + suffix + ".json"))) return;
            if (phase == 2) { complete = true; return; }
            ++phase;
            stable = 0;
            JsonObject config = new com.google.gson.JsonParser().parse(new String(Files.readAllBytes(directory.resolve("config/spectra-cosmetics.json")), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray wear = new JsonArray();
            if (HOST) wear.add("wisp"); else if (phase == 1) wear.add("fox_tail");
            config.add("wear", wear);
            Files.write(directory.resolve("config/spectra-cosmetics.json"), config.toString().getBytes(StandardCharsets.UTF_8));
            return;
        }
        // Host and guest outfits of each phase; a test that changes the website wardrobe names its own.
        String[] expected = System.getProperty("spectra.cosmetics.selftest.expect", "crystal_crown|moth_wings|wisp|fox_tail|wisp|").split("[|]", -1);
        String wantedLocal = expected[phase * 2 + (HOST ? 0 : 1)];
        String wantedRemote = expected[phase * 2 + (HOST ? 1 : 0)];
        for (var player : game.level.players()) {
            var items = Cosmetics.wornBy(player).items();
            String wanted = Platform.isLocal(player) ? wantedLocal : wantedRemote;
            if (wanted.isEmpty() ? !items.isEmpty() : items.size() != 1 || !items.get(0).cosmetic().id().equals(wanted)) { stable = 0; return; }
            if (!Cosmetics.hasBadge(player)) { stable = 0; return; }
        }
        game.gui.hud.getChat().clearMessages(false);
        game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        if (++stable < 40) return;
        JsonObject proof = new JsonObject();
        proof.addProperty("nonce", System.getProperty("spectra.cosmetics.selftest.nonce"));
        proof.addProperty("observer", game.player.getGameProfile().name());
        proof.addProperty("role", HOST ? "host" : "guest");
        proof.addProperty("phase", phase);
        proof.addProperty("nameBadges", Nameplate.decorated());
        proof.addProperty("particleQuads", Cosmetics.particleQuads());
        if (!HOST && phase > 0 && Cosmetics.particleQuads() != 0) throw new AssertionError("Wisp added unexpected particles");
        int badgeWidth = game.font.width((net.minecraft.network.chat.Component) Platform.badgeName(net.minecraft.network.chat.Component.literal("")));
        int missingWidth = game.font.width(net.minecraft.network.chat.Component.literal("\ue000 "));
        if (badgeWidth <= missingWidth) throw new AssertionError("Badge font missing: " + badgeWidth + " <= " + missingWidth);
        proof.addProperty("badgeFontWidth", badgeWidth);
        proof.addProperty("missingFontWidth", missingWidth);
        proof.addProperty("players", game.level.players().size());
        proof.addProperty("renderedCosmeticPasses", Cosmetics.renderCount());
        proof.addProperty("firstPerson", true);
        JsonArray observed = new JsonArray();
        for (var player : game.level.players()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", player.getGameProfile().name());
            entry.addProperty("uuid", Platform.uuid(player).toString());
            entry.addProperty("local", Platform.isLocal(player));
            entry.addProperty("badge", Cosmetics.hasBadge(player));
            JsonArray ids = new JsonArray();
            for (var item : Cosmetics.wornBy(player).items()) ids.add(item.cosmetic().id());
            entry.add("visibleCosmetics", ids);
            observed.add(entry);
        }
        proof.add("observed", observed);
        Files.write(directory.resolve("multiplayer-" + suffix + ".json"), proof.toString().getBytes(StandardCharsets.UTF_8));
        TestPlatform.shot(game, "multiplayer-" + suffix + "-" + (HOST ? "host" : "guest"));
        System.out.println("SPECTRA_MULTIPLAYER_SYNCHRONIZED " + proof);
    }
}
