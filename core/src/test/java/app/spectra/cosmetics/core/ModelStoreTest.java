package app.spectra.cosmetics.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import static org.junit.jupiter.api.Assertions.*;

class ModelStoreTest {
    private static final String TOKEN = String.join("", Collections.nCopies(43, "a"));
    @TempDir Path cache;

    /** A w×h RGBA PNG, all one color. */
    static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        for (int y = 0; y < height; y++) { raw.write(0); for (int x = 0; x < width; x++) raw.write(new byte[] {(byte) 200, 40, 40, (byte) 255}); }
        Deflater deflater = new Deflater(); deflater.setInput(raw.toByteArray()); deflater.finish();
        byte[] buffer = new byte[raw.size() + 64]; int length = deflater.deflate(buffer);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        chunk(out, "IHDR", new byte[] {0, 0, (byte) (width >> 8), (byte) width, 0, 0, (byte) (height >> 8), (byte) height, 8, 6, 0, 0, 0});
        chunk(out, "IDAT", java.util.Arrays.copyOf(buffer, length));
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String name, byte[] data) throws IOException {
        out.write(new byte[] {(byte) (data.length >> 24), (byte) (data.length >> 16), (byte) (data.length >> 8), (byte) data.length});
        byte[] type = name.getBytes(StandardCharsets.US_ASCII); out.write(type); out.write(data);
        CRC32 crc = new CRC32(); crc.update(type); crc.update(data); long c = crc.getValue();
        out.write(new byte[] {(byte) (c >> 24), (byte) (c >> 16), (byte) (c >> 8), (byte) c});
    }

    static byte[] bundle(String slot) throws IOException {
        JsonObject files = new JsonObject();
        files.add("geometry.json", new JsonParser().parse("{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{\"texture_width\":16,\"texture_height\":16},\"bones\":[{\"name\":\"head\",\"pivot\":[0,24,0],\"cubes\":[{\"origin\":[-2,32,-2],\"size\":[4,2,4],\"uv\":[0,0]}]}]}]}"));
        files.addProperty("texture.png", Base64.getEncoder().encodeToString(png(16, 16)));
        files.addProperty("../../escape.png", Base64.getEncoder().encodeToString(png(16, 16)));
        files.addProperty("script.js", "alert(1)");
        JsonObject root = new JsonObject();
        root.addProperty("format", 1); root.addProperty("slot", slot); root.add("files", files);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static final class Service implements AutoCloseable {
        final HttpServer server; final Map<String, byte[]> files = new HashMap<>(); final AtomicInteger requests = new AtomicInteger();
        Service() throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/cosmetics/", exchange -> {
                requests.incrementAndGet();
                if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) { exchange.sendResponseHeaders(404, -1); exchange.close(); return; }
                byte[] body = files.get(exchange.getRequestURI().getPath().substring("/api/cosmetics".length()));
                if (body == null) { exchange.sendResponseHeaders(404, -1); exchange.close(); return; }
                exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
            });
            server.start();
        }
        WardrobeClient client() { return new WardrobeClient("http://127.0.0.1:" + server.getAddress().getPort() + "/api/cosmetics", TOKEN); }
        @Override public void close() { server.stop(0); }
    }

    @Test void fetchesAPublishedBundleOnceByHashAndWearsItOfflineFromTheCache() throws Exception {
        byte[] content = bundle("head");
        String hash = ModelStore.sha512(content);
        try (Service service = new Service(); WardrobeClient client = service.client(); ModelStore store = new ModelStore(cache, client)) {
            service.files.put("/models/" + hash, content);
            assertNull(store.bundle(hash), "the game never waits for the network");
            store.await(3000);
            ModelStore.Bundle bundle = store.bundle(hash);
            assertEquals("head", bundle.slot);
            assertEquals(java.util.Arrays.asList("geometry.json", "texture.png"), new java.util.TreeSet<>(bundle.files().keySet()).stream().collect(java.util.stream.Collectors.toList()));
            assertNotNull(Model.parse(new JsonParser().parse(new String(bundle.files().get("geometry.json"), StandardCharsets.UTF_8)).getAsJsonObject()));
            assertArrayEquals(content, Files.readAllBytes(cache.resolve(hash + ".spectra-cosmetic")));
            assertEquals(1, service.requests.get());
        }
        try (ModelStore offline = new ModelStore(cache, null)) {
            offline.bundle(hash); offline.await(3000);
            assertEquals("head", offline.bundle(hash).slot);
        }
    }

    @Test void refusesAFileWhoseBytesDoNotMatchItsHashAndRemovesATamperedCopy() throws Exception {
        byte[] content = bundle("head"), other = bundle("back");
        String hash = ModelStore.sha512(content);
        try (Service service = new Service(); WardrobeClient client = service.client(); ModelStore store = new ModelStore(cache, client)) {
            service.files.put("/models/" + hash, other);
            store.bundle(hash); store.await(3000);
            assertNull(store.bundle(hash));
            assertFalse(Files.exists(cache.resolve(hash + ".spectra-cosmetic")));
        }
        Files.write(cache.resolve(hash + ".spectra-cosmetic"), other);
        try (Service service = new Service(); WardrobeClient client = service.client(); ModelStore store = new ModelStore(cache, client)) {
            service.files.put("/models/" + hash, content);
            store.bundle(hash); store.await(3000);
            assertEquals("head", store.bundle(hash).slot, "a cached copy that no longer matches is fetched again");
            assertArrayEquals(content, Files.readAllBytes(cache.resolve(hash + ".spectra-cosmetic")));
        }
    }

    @Test void neverLeavesTheCacheFolderOrAsksForAnythingButAHash() throws Exception {
        try (Service service = new Service(); WardrobeClient client = service.client(); ModelStore store = new ModelStore(cache.resolve("inner"), client)) {
            for (String bad : new String[] {"../../outside", "..\\x", "B" + String.join("", Collections.nCopies(127, "b")), "", "a/b"}) {
                assertNull(store.bundle(bad)); assertNull(store.cape(bad));
            }
            store.await(1000);
            assertEquals(0, service.requests.get());
            assertThrows(IOException.class, () -> client.download("../models", String.join("", Collections.nCopies(128, "a")), 10));
            try (java.util.stream.Stream<Path> files = Files.walk(cache)) { assertEquals(1, files.count(), "nothing was written anywhere"); }
        }
    }

    @Test void refusesOversizedAndMalformedBundles() throws Exception {
        byte[] huge = new byte[ModelStore.MAX_BUNDLE + 1];
        java.util.Arrays.fill(huge, (byte) ' ');
        try (Service service = new Service(); WardrobeClient client = service.client(); ModelStore store = new ModelStore(cache, client)) {
            service.files.put("/models/" + ModelStore.sha512(huge), huge);
            store.bundle(ModelStore.sha512(huge)); store.await(3000);
            assertNull(store.bundle(ModelStore.sha512(huge)));
            assertEquals(1, store.failures().size());
        }
        for (String broken : new String[] {"{\"format\":2,\"slot\":\"head\",\"files\":{\"geometry.json\":{}}}", "{\"format\":1,\"slot\":\"../x\",\"files\":{}}",
                "{\"format\":1,\"slot\":\"head\",\"files\":{\"texture.png\":\"bm90IGEgcG5n\"}}", "{\"format\":1,\"slot\":\"head\",\"files\":{}}", "[]", "not json"})
            assertThrows(IOException.class, () -> ModelStore.Bundle.parse(broken.getBytes(StandardCharsets.UTF_8)), broken);
    }

    @Test void laysACapeOutAsTheGamesOwnCapeWithWingsFromItsOuterSide() throws Exception {
        int[] pixels = new int[44 * 34];
        for (int i = 0; i < pixels.length; i++) pixels[i] = 0xFF000000 | (i % 44) << 8 | i / 44;
        Png cape = Png.read(ModelStore.vanillaCape(new Png(44, 34, pixels).write()));
        assertEquals(128, cape.width); assertEquals(64, cape.height);
        assertEquals(pixels[3 * 44 + 5], cape.pixels[3 * 128 + 5]);
        // The wing's broad face starts with the cape's outer side, top left.
        assertEquals(pixels[2 * 44 + 2], cape.pixels[4 * 128 + 48]);
        assertSame(null, ModelStore.vanillaCape(new Png(30, 30, new int[900]).write()));
        byte[] own = new Png(64, 32, new int[2048]).write();
        assertSame(own, ModelStore.vanillaCape(own));
    }

    @Test void drawsACapeTextureInEveryWebsiteLayoutAndFetchesACustomCapeByHash() throws Exception {
        for (int[] size : new int[][] {{64, 32}, {22, 17}, {88, 68}, {1408, 1088}, {128, 64}}) {
            String geometry = ModelStore.capeGeometry(size[0], size[1]);
            assertNotNull(geometry, size[0] + "x" + size[1]);
            assertTrue(Model.parse(new JsonParser().parse(geometry).getAsJsonObject()).quadCount() > 0);
        }
        assertNull(ModelStore.capeGeometry(64, 64)); assertNull(ModelStore.capeGeometry(0, 0));
        byte[] night = png(128, 64), plain = png(64, 32);
        JsonObject cape = new JsonParser().parse("{\"custom\":true,\"presets\":[{\"id\":\"default\",\"label\":\"Default\",\"texture\":\"" + Base64.getEncoder().encodeToString(plain)
            + "\"},{\"id\":\"night\",\"label\":\"Night\",\"texture\":\"" + Base64.getEncoder().encodeToString(night) + "\"}]}").getAsJsonObject();
        JsonObject files = new JsonObject(); files.add("cape.json", cape); files.addProperty("texture.png", Base64.getEncoder().encodeToString(plain));
        JsonObject root = new JsonObject(); root.addProperty("format", 1); root.addProperty("slot", "cloak"); root.add("files", files);
        ModelStore.Bundle bundle = ModelStore.Bundle.parse(root.toString().getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(night, bundle.capeTexture("night"));
        assertArrayEquals(plain, bundle.capeTexture("gone"));
        assertArrayEquals(new int[] {128, 64}, ModelStore.pngSize(bundle.capeTexture("night")));
        try (Service service = new Service(); WardrobeClient client = service.client(); ModelStore store = new ModelStore(cache, client)) {
            byte[] upload = png(352, 272);
            service.files.put("/capes/" + ModelStore.sha512(upload), upload);
            byte[] notPng = "<html>".getBytes(StandardCharsets.UTF_8);
            service.files.put("/capes/" + ModelStore.sha512(notPng), notPng);
            store.cape(ModelStore.sha512(upload)); store.cape(ModelStore.sha512(notPng)); store.await(3000);
            assertArrayEquals(upload, store.cape(ModelStore.sha512(upload)));
            assertNull(store.cape(ModelStore.sha512(notPng)));
        }
    }
}
