package app.spectra.cosmetics.core;

import com.sun.net.httpserver.HttpServer;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class WardrobeClientTest {
    private static final UUID PLAYER = UUID.fromString("c157afbf-d3ae-3ee2-a8ed-c832d4745939");
    private static final String TOKEN = String.join("", Collections.nCopies(43, "a"));

    @Test void refusesUnencryptedRemoteEndpointsAndAccountTokens() {
        assertThrows(IllegalArgumentException.class, () -> new WardrobeClient("http://example.com/api/cosmetics", TOKEN));
        assertThrows(IllegalArgumentException.class, () -> new WardrobeClient("https://example.com/api/cosmetics?redirect=1", TOKEN));
        assertThrows(IllegalArgumentException.class, () -> new WardrobeClient("https://example.com/api/cosmetics", "minecraft-account-token"));
    }

    @Test void readsEachUuidOutfitWithoutBlockingTheGameAndExpiresIt() throws Exception {
        AtomicReference<JsonObject> request = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        CountDownLatch arrived = new CountDownLatch(1), release = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/cosmetics/state", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            request.set(new JsonParser().parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject());
            arrived.countDown();
            try { release.await(2, TimeUnit.SECONDS); } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
            byte[] body = ("{\"protocol\":1,\"ttl\":1000,\"players\":[{\"uuid\":\"" + PLAYER
                + "\",\"wear\":[\"moth_wings\",\"stardust_trail\",\"../untrusted_file\",\"https://x/y\"],\"badge\":true},{\"uuid\":\"00000000-0000-0000-0000-000000000001\",\"wear\":[\"wisp\"],\"badge\":true}]}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try (WardrobeClient client = new WardrobeClient("http://127.0.0.1:" + server.getAddress().getPort() + "/api/cosmetics", TOKEN)) {
            assertTimeout(Duration.ofMillis(200), () -> client.tick(Collections.singletonList(PLAYER), Arrays.asList("crystal_crown", "stardust_aura", "local_model"), true));
            assertTrue(arrived.await(2, TimeUnit.SECONDS)); assertNull(client.outfit(PLAYER));
            release.countDown();
            assertTimeoutPreemptively(Duration.ofSeconds(3), () -> { while (client.outfit(PLAYER) == null) Thread.sleep(10); });
            assertEquals(Arrays.asList("moth_wings", "stardust_trail"), client.outfit(PLAYER).wear);
            assertTrue(client.outfit(PLAYER).badge);
            assertNull(client.outfit(UUID.fromString("00000000-0000-0000-0000-000000000001")));
            assertEquals("Bearer " + TOKEN, auth.get());
            assertEquals("[\"crystal_crown\",\"stardust_aura\",\"local_model\"]", request.get().getAsJsonArray("wear").toString());
            assertEquals(2, request.get().get("protocol").getAsInt());
            assertNull(client.ownWear(), "a protocol 1 service names no website outfit");
            assertTimeoutPreemptively(Duration.ofSeconds(3), () -> { while (client.outfit(PLAYER) != null) Thread.sleep(10); });
        } finally { release.countDown(); server.stop(0); }
    }

    @Test void protocolTwoNamesTheWebsiteOutfitAndTheBundleOfEveryWornCosmetic() throws Exception {
        String hash = String.join("", Collections.nCopies(128, "b"));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/cosmetics/state", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] body = ("{\"protocol\":2,\"ttl\":5000,\"wear\":[\"Hx7Lk2Qa\",\"wisp\"],\"looks\":{\"Hx7Lk2Qa\":{\"height\":1.5},\"wisp\":{\"mirror\":true},\"fox_tail\":{\"glow\":false}},"
                + "\"models\":{\"Hx7Lk2Qa\":{\"sha512\":\"" + hash + "\",\"slot\":\"head\"},\"../x\":{\"sha512\":\"" + hash + "\"},\"Cp9Rt4Zm\":{\"sha512\":\"not-a-hash\"}},"
                + "\"players\":[{\"uuid\":\"" + PLAYER + "\",\"wear\":[\"Cp9Rt4Zm\"],\"badge\":true,\"looks\":{\"Cp9Rt4Zm\":{\"cape\":\"night\"}}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try (WardrobeClient client = new WardrobeClient("http://127.0.0.1:" + server.getAddress().getPort() + "/api/cosmetics", TOKEN)) {
            client.tick(Collections.singletonList(PLAYER), Collections.singletonList("fox_tail"), true);
            assertTimeoutPreemptively(Duration.ofSeconds(3), () -> { while (client.ownWear() == null) Thread.sleep(10); });
            assertEquals(Arrays.asList("Hx7Lk2Qa", "wisp"), client.ownWear(), "the website wardrobe, not the stale list the game sent");
            assertEquals(1.5f, client.ownLooks().get("Hx7Lk2Qa").height());
            assertFalse(client.ownLooks().containsKey("fox_tail"));
            assertEquals(hash, client.model("Hx7Lk2Qa"));
            assertNull(client.model("../x")); assertNull(client.model("Cp9Rt4Zm"));
            assertEquals(Collections.singletonList("Cp9Rt4Zm"), client.outfit(PLAYER).wear);
            assertEquals("night", client.outfit(PLAYER).look("Cp9Rt4Zm").cape());
        } finally { server.stop(0); }
    }
}
