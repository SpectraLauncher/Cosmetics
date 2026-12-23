package app.spectra.cosmetics.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ConnectScreen;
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
        MinecraftClient game = (MinecraftClient) instance;
        if (complete) return;
        if (!started && !TestPlatform.ready(game)) return;
        if (!started && game.currentScreen != null && !(game.currentScreen instanceof TitleScreen)) {
            game.setScreen(new TitleScreen()); return;
        }
        if (!started && game.currentScreen instanceof TitleScreen) {
            started = true;
            game.options.pauseOnLostFocus = false;
            game.options.hudHidden = false;
            game.options.viewDistance = 4;
            if (HOST) TestPlatform.createWorld(game);
            else game.setScreen(new ConnectScreen(new TitleScreen(), game, "127.0.0.1", PORT));
            return;
        }
        if (game.player == null || game.world == null) return;
        game.options.perspective = 0;
        if (HOST && !published) {
            String actualPort = game.getServer().getPort(net.minecraft.world.level.LevelInfo.GameMode.CREATIVE, true);
            game.getServer().setOnlineMode(false);
            if (actualPort == null) throw new AssertionError("LAN publish failed");
            published = true;
            Files.write(game.runDirectory.toPath().resolve("multiplayer-ready"), actualPort.getBytes(StandardCharsets.UTF_8));
        }
        if (game.world.playerEntities.size() < 2) { together = 0; return; }
        ++together;
        if (HOST && together == 20) {
            int x = (int) Math.floor(game.player.x), y = (int) Math.floor(game.player.y), z = (int) Math.floor(game.player.z);
            TestPlatform.command(game, "tp SpectraHost " + x + " " + y + " " + z + " 0 0");
            TestPlatform.command(game, "tp SpectraGuest " + x + " " + y + " " + (z + 4) + " 180 0");
            TestPlatform.command(game, "time set 1000");
            TestPlatform.command(game, "weather clear");
        }
        if (together == 100 || together == 400) {
            JsonObject debug = new JsonObject(); debug.addProperty("badges", Nameplate.decorated());
            debug.addProperty("rendered", Cosmetics.renderCount()); debug.addProperty("yaw", game.player.yaw);
            debug.addProperty("pitch", game.player.pitch); debug.addProperty("hidden", game.options.hudHidden);
            debug.addProperty("screen", game.currentScreen == null ? "none" : game.currentScreen.getClass().getName());
            JsonArray peers = new JsonArray();
            for (net.minecraft.entity.player.PlayerEntity other : game.world.playerEntities) {
                JsonObject row = new JsonObject(); row.addProperty("uuid", Platform.uuid(other).toString());
                row.addProperty("name", other.getGameProfile().getName()); row.addProperty("badge", Cosmetics.hasBadge(other));
                row.addProperty("items", Cosmetics.wornBy(other).items().size()); row.addProperty("x", other.x); row.addProperty("y", other.y); row.addProperty("z", other.z);
                peers.add(row);
            }
            debug.add("players", peers);
            Files.write(game.runDirectory.toPath().resolve("multiplayer-debug.json"), debug.toString().getBytes(StandardCharsets.UTF_8));
            TestPlatform.shot(game, "multiplayer-debug-" + together);
        }
        if (together < 100 || Nameplate.decorated() == 0) return;
        java.nio.file.Path directory = game.runDirectory.toPath();
        String suffix = phase == 0 ? "initial" : phase == 1 ? "live" : "proof";
        if (Files.exists(directory.resolve("multiplayer-" + suffix + ".json"))) {
            if (!Files.exists(directory.getParent().resolve(HOST ? "guest" : "host").resolve("multiplayer-" + suffix + ".json"))) return;
            if (phase == 2) { complete = true; return; }
            ++phase;
            stable = 0;
            JsonObject config = new com.google.gson.JsonParser().parse(new String(Files.readAllBytes(directory.resolve("config/spectra-cosmetics.json")), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray wear = new JsonArray();
            if (HOST) wear.add(new com.google.gson.JsonPrimitive("wisp")); else if (phase == 1) wear.add(new com.google.gson.JsonPrimitive("fox_tail"));
            config.add("wear", wear);
            Files.write(directory.resolve("config/spectra-cosmetics.json"), config.toString().getBytes(StandardCharsets.UTF_8));
            return;
        }
        // Host and guest outfits of each phase; a test that changes the website wardrobe names its own.
        String[] expected = System.getProperty("spectra.cosmetics.selftest.expect", "crystal_crown|moth_wings|wisp|fox_tail|wisp|").split("[|]", -1);
        String wantedLocal = expected[phase * 2 + (HOST ? 0 : 1)];
        String wantedRemote = expected[phase * 2 + (HOST ? 1 : 0)];
        for (net.minecraft.entity.player.PlayerEntity player : game.world.playerEntities) {
            java.util.List<Worn.Item> items = Cosmetics.wornBy(player).items();
            String wanted = Platform.isLocal(player) ? wantedLocal : wantedRemote;
            if (wanted.isEmpty() ? !items.isEmpty() : items.size() != 1 || !items.get(0).cosmetic().id().equals(wanted)) { stable = 0; return; }
            if (!Cosmetics.hasBadge(player)) { stable = 0; return; }
        }
        game.inGameHud.getChatHud().clear();
        if (++stable < 40) return;
        JsonObject proof = new JsonObject();
        proof.addProperty("nonce", System.getProperty("spectra.cosmetics.selftest.nonce"));
        proof.addProperty("observer", game.player.getGameProfile().getName());
        proof.addProperty("role", HOST ? "host" : "guest");
        proof.addProperty("phase", phase);
        proof.addProperty("nameBadges", Nameplate.decorated());
        proof.addProperty("particleQuads", Cosmetics.particleQuads());
        if (!HOST && phase > 0 && Cosmetics.particleQuads() != 0) throw new AssertionError("Wisp added unexpected particles");
        proof.addProperty("players", game.world.playerEntities.size());
        proof.addProperty("renderedCosmeticPasses", Cosmetics.renderCount());
        proof.addProperty("firstPerson", true);
        JsonArray observed = new JsonArray();
        for (net.minecraft.entity.player.PlayerEntity player : game.world.playerEntities) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", player.getGameProfile().getName());
            entry.addProperty("uuid", Platform.uuid(player).toString());
            entry.addProperty("local", Platform.isLocal(player));
            entry.addProperty("badge", Cosmetics.hasBadge(player));
            JsonArray ids = new JsonArray();
            for (Worn.Item item : Cosmetics.wornBy(player).items()) ids.add(new com.google.gson.JsonPrimitive(item.cosmetic().id()));
            entry.add("visibleCosmetics", ids);
            observed.add(entry);
        }
        proof.add("observed", observed);
        Files.write(directory.resolve("multiplayer-" + suffix + ".json"), proof.toString().getBytes(StandardCharsets.UTF_8));
        TestPlatform.shot(game, "multiplayer-" + suffix + "-" + (HOST ? "host" : "guest"));
        System.out.println("SPECTRA_MULTIPLAYER_SYNCHRONIZED " + proof);
    }
}
