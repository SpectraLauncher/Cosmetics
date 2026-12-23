package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LookTest {
    private static final String ASSETS = "../fabric-common/src/main/resources/cosmetics/";

    private static byte[] bytes(String path) throws IOException {
        java.nio.file.Path file = java.nio.file.Paths.get(ASSETS + path);
        return java.nio.file.Files.readAllBytes(file);
    }

    private static JsonObject json(String text) { return new JsonParser().parse(text).getAsJsonObject(); }

    private static JsonObject geometry(String id) throws IOException {
        return json(new String(bytes(id + "/geometry.json"), StandardCharsets.UTF_8));
    }

    @Test void readsBundledTexturesAndWritesThemBackUnchanged() throws IOException {
        for (String id : new String[] {"crystal_crown/texture.png", "moth_wings/texture.png", "moth_wings/emissive.png", "fox_tail/texture.png", "wisp/emissive.png"}) {
            Png image = Png.read(bytes(id));
            Png again = Png.read(image.write());
            assertEquals(image.width, again.width);
            assertArrayEquals(image.pixels, again.pixels, id);
        }
        assertThrows(IOException.class, () -> Png.read(new byte[] {1, 2, 3}));
    }

    @Test void theAuthoredColorMovesExactlyToTheChosenOne() {
        Look look = Look.parse(json("{\"colors\":[{\"layer\":\"base\",\"from\":\"#8868a1\",\"to\":\"#2f9e5a\"}]}"));
        assertEquals(0xff2f9e5a, look.shift(Look.Layer.BASE).apply(0xff8868a1));
        assertEquals(0x80000000, look.shift(Look.Layer.BASE).apply(0x80000000) & 0xff000000);
        Look grey = Look.parse(json("{\"colors\":[{\"layer\":\"base\",\"from\":\"#d27430\",\"to\":\"#808080\"}]}"));
        int white = grey.shift(Look.Layer.BASE).apply(0xffffffff);
        assertEquals(white >> 16 & 255, white >> 8 & 255);
    }

    @Test void recolorsBaseAndGlowSeparatelyByTheEmissiveMask() throws IOException {
        byte[] texture = bytes("moth_wings/texture.png"), emissive = bytes("moth_wings/emissive.png");
        Png before = Png.read(texture), mask = Png.read(emissive);
        Look look = Look.parse(json("{\"colors\":[{\"layer\":\"base\",\"from\":\"#8868a1\",\"to\":\"#2f9e5a\"}]}"));
        Png after = Png.read(look.texture(texture, emissive));
        int changed = 0, glowChanged = 0;
        for (int i = 0; i < before.pixels.length; i++) {
            if (before.pixels[i] >>> 24 == 0) { assertEquals(before.pixels[i], after.pixels[i]); continue; }
            boolean lit = mask.pixels[i] >>> 24 >= 128;
            if (before.pixels[i] != after.pixels[i]) { if (lit) glowChanged++; else changed++; }
        }
        assertTrue(changed > 100);
        assertEquals(0, glowChanged);
        assertSame(texture, Look.PLAIN.texture(texture, emissive));
        Look glow = Look.parse(json("{\"colors\":[{\"layer\":\"glow\",\"from\":\"#f4cd7d\",\"to\":\"#00ffff\"}]}"));
        assertFalse(Arrays.equals(Png.read(emissive).pixels, Png.read(glow.emissive(emissive)).pixels));
    }

    @Test void stylesHideBonesWithTheirChildren() throws IOException {
        Look band = Look.parse(json("{\"hide\":[\"gem\",\"ring\"]}"));
        Set<String> names = new HashSet<>();
        for (JsonElement bone : band.geometry(geometry("crystal_crown")).getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones"))
            names.add(bone.getAsJsonObject().get("name").getAsString());
        assertTrue(names.contains("band"));
        for (String gone : new String[] {"gem", "ring", "shard0", "shard3"}) assertFalse(names.contains(gone), gone);
        assertTrue(Model.parse(band.geometry(geometry("crystal_crown"))).quadCount() < Model.parse(geometry("crystal_crown")).quadCount());
    }

    @Test void mirroringMovesAFreeCompanionToTheOtherSide() throws IOException {
        JsonObject authored = geometry("wisp"), mirrored = Look.parse(json("{\"mirror\":true}")).geometry(authored);
        float[] left = centre(Model.parse(authored)), right = centre(Model.parse(mirrored));
        assertTrue(left[0] > 4);
        assertEquals(-left[0], right[0], 1e-3);
        assertEquals(left[1], right[1], 1e-3);
        assertEquals(authored.toString(), geometry("wisp").toString(), "the authored geometry is left alone");
    }

    @Test void facesPointOutAndTheOutlineIsAClosedInsideOutShell() throws IOException {
        for (String id : new String[] {"crystal_crown", "moth_wings", "fox_tail", "wisp"}) {
            JsonObject file = geometry(id);
            assertWinding(Model.parse(file), 1, id);
            assertWinding(Model.parse(Look.parse(json("{\"mirror\":true}")).geometry(file)), 1, id + " mirrored");
            Model hull = Model.outline(file, Look.OUTLINE_WIDTH);
            assertWinding(hull, 1, id + " outline");
            for (Model.Bone bone : bonesOf(hull)) {
                if (bone.quads.isEmpty()) continue;
                assertEquals(0, bone.quads.size() % 6, id + "/" + bone.name);
                Map<String, Integer> corners = new HashMap<>();
                for (float[] q : bone.quads) for (int c = 0; c < 20; c += 5) corners.merge(String.format("%.3f,%.3f,%.3f", q[c], q[c + 1], q[c + 2]), 1, Integer::sum);
                for (Map.Entry<String, Integer> corner : corners.entrySet()) assertEquals(0, corner.getValue() % 3, id + "/" + bone.name + " " + corner.getKey());
            }
        }
    }

    @Test void refusesMalformedLooksInsteadOfGuessing() {
        for (String bad : new String[] {"{\"colors\":[{\"layer\":\"sky\",\"from\":\"#000000\",\"to\":\"#ffffff\"}]}", "{\"outline\":\"black\"}", "{\"spin\":true}"})
            assertThrows(RuntimeException.class, () -> Look.parse(json(bad)), bad);
        Map<String, Look> looks = Look.parseAll(json("{\"wisp\":{\"mirror\":true},\"fox_tail\":{\"outline\":\"red\"},\"moth_wings\":{}}"));
        assertEquals(Collections.singleton("wisp"), looks.keySet());
        assertTrue(Look.parse(json("{}")).isPlain());
        assertEquals(Look.parse(json("{\"mirror\":true}")), Look.parse(json("{\"mirror\":true}")));
    }

    private static String plane(String name, String parent, int u) {
        return "{\"name\":\"" + name + "\"," + (parent == null ? "" : "\"parent\":\"" + parent + "\",") + "\"pivot\":[0,24,0],\"cubes\":[{\"origin\":[-2,20,2],\"size\":[4,4,0],\"uv\":{\"south\":{\"uv\":[" + u + ",0],\"uv_size\":[4,4]}}}]}";
    }

    @Test void colorChannelsTakeTheirColorFromTheNearestColorBone() throws IOException {
        assertEquals(0, Model.channelOf("color_0"));
        assertEquals(2, Model.channelOf("color_2_left_wing"));
        assertEquals(-1, Model.channelOf("color_10"));
        assertEquals(-1, Model.channelOf("wing"));
        Model model = Model.parse(json("{\"minecraft:geometry\":[{\"description\":{\"texture_width\":16,\"texture_height\":16},\"bones\":["
            + plane("body", null, 0) + "," + plane("color_1_wing", "body", 4) + "," + plane("feather", "color_1_wing", 8) + "]}]}"));
        int[] map = model.channelMap(16, 16);
        assertEquals(Model.UNTINTED, map[0]);
        assertEquals(1, map[4]);
        assertEquals(1, map[8]);
        assertEquals(-1, map[15 * 16]);
        int[] white = new int[16 * 16];
        java.util.Arrays.fill(white, 0xffffffff);
        white[5] = 0xff808080;
        Png tinted = Png.read(Look.tint(new Png(16, 16, white).write(), model, new int[] {0x00ff00, 0xff3040}));
        assertEquals(0xffff3040, tinted.pixels[4]);
        assertEquals(0xff801820, tinted.pixels[5]);
        assertEquals(0xffffffff, tinted.pixels[0]);
    }

    @Test void chosenChannelColorsOverrideTheDefaults() {
        int[] defaults = Look.channelDefaults(json("{\"a\":[{\"label\":\"Petals\",\"default\":\"#f7a8c4\"},{\"label\":\"Sparkles\",\"default\":\"#fff6a8\"}]}").get("a"));
        assertArrayEquals(new int[] {0xf7a8c4, 0xfff6a8}, defaults);
        assertArrayEquals(defaults, Look.PLAIN.tints(defaults));
        assertArrayEquals(new int[] {0xf7a8c4, 0x00ff00}, Look.parse(json("{\"tints\":[\"#f7a8c4\",\"#00ff00\"]}")).tints(defaults));
        assertFalse(Look.parse(json("{\"tints\":[\"#00ff00\"]}")).isPlain());
        assertThrows(RuntimeException.class, () -> Look.parse(json("{\"tints\":[\"green\"]}")));
    }

    @Test void theServiceSendsLooksForOthersAndForTheLocalPlayer() throws Exception {
        UUID player = UUID.fromString("c157afbf-d3ae-3ee2-a8ed-c832d4745939");
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/cosmetics/state", exchange -> {
            byte[] body = ("{\"protocol\":1,\"ttl\":5000,\"looks\":{\"wisp\":{\"mirror\":true},\"fox_tail\":{\"glow\":false}},\"players\":[{\"uuid\":\"" + player
                + "\",\"wear\":[\"moth_wings\"],\"badge\":true,\"looks\":{\"moth_wings\":{\"outline\":\"#ffffff\"},\"wisp\":{\"mirror\":true}}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try (WardrobeClient client = new WardrobeClient("http://127.0.0.1:" + server.getAddress().getPort() + "/api/cosmetics", String.join("", Collections.nCopies(43, "a")))) {
            client.tick(Collections.singletonList(player), Collections.singletonList("wisp"), true);
            assertTimeoutPreemptively(Duration.ofSeconds(3), () -> { while (client.outfit(player) == null) Thread.sleep(10); });
            assertEquals(0xffffff, client.outfit(player).look("moth_wings").outline());
            assertTrue(client.outfit(player).look("wisp").isPlain(), "looks only for worn cosmetics");
            assertEquals(Collections.singleton("wisp"), client.ownLooks().keySet());
        } finally { server.stop(0); }
    }

    private static List<Model.Bone> bonesOf(Model model) {
        List<Model.Bone> all = new java.util.ArrayList<>();
        for (String name : names(model)) all.add(model.bone(name));
        return all;
    }

    private static List<String> names(Model model) {
        List<String> found = new java.util.ArrayList<>();
        try {
            java.lang.reflect.Field field = Model.class.getDeclaredField("bones");
            field.setAccessible(true);
            found.addAll(((Map<String, ?>) field.get(model)).keySet());
        } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
        return found;
    }

    private static float[] centre(Model model) {
        float[] sum = new float[3]; int n = 0;
        for (Model.Bone bone : bonesOf(model)) for (float[] q : bone.quads) for (int c = 0; c < 20; c += 5) { sum[0] += q[c]; sum[1] += q[c + 1]; sum[2] += q[c + 2]; n++; }
        return new float[] {sum[0] / n, sum[1] / n, sum[2] / n};
    }

    private static void assertWinding(Model model, int sign, String what) {
        for (Model.Bone bone : bonesOf(model)) for (float[] q : bone.quads) {
            float ax = q[5] - q[0], ay = q[6] - q[1], az = q[7] - q[2], bx = q[10] - q[0], by = q[11] - q[1], bz = q[12] - q[2];
            float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
            float dot = cx * q[20] + cy * q[21] + cz * q[22];
            if (Math.abs(cx) + Math.abs(cy) + Math.abs(cz) < 1e-6) continue;
            assertTrue(dot * sign > 0, what + "/" + bone.name);
        }
    }

    @Test void raisesTheWholeModelAndPicksACapeDesign() {
        Look look = Look.parse(new com.google.gson.JsonParser().parse("{\"height\":1.5,\"cape\":\"night\"}"));
        assertEquals(1.5f, look.height()); assertEquals("night", look.cape()); assertFalse(look.isPlain());
        assertNotEquals(Look.parse(new com.google.gson.JsonParser().parse("{\"height\":1}")).key(), look.key());
        com.google.gson.JsonObject file = new com.google.gson.JsonParser().parse("{\"minecraft:geometry\":[{\"description\":{\"texture_width\":16,\"texture_height\":16},\"bones\":["
            + "{\"name\":\"head\",\"pivot\":[0,24,0]},{\"name\":\"hat\",\"parent\":\"head\",\"pivot\":[0,32,0],\"cubes\":[{\"origin\":[-2,32,-2],\"size\":[4,2,4],\"pivot\":[0,33,0],\"rotation\":[0,10,0],\"uv\":[0,0]}]}]}]}").getAsJsonObject();
        com.google.gson.JsonArray bones = look.geometry(file).getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        assertEquals(25.5f, bones.get(0).getAsJsonObject().getAsJsonArray("pivot").get(1).getAsFloat());
        com.google.gson.JsonObject cube = bones.get(1).getAsJsonObject().getAsJsonArray("cubes").get(0).getAsJsonObject();
        assertEquals(33.5f, cube.getAsJsonArray("origin").get(1).getAsFloat());
        assertEquals(34.5f, cube.getAsJsonArray("pivot").get(1).getAsFloat());
        assertEquals(32f, file.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").get(1).getAsJsonObject().getAsJsonArray("cubes").get(0).getAsJsonObject().getAsJsonArray("origin").get(1).getAsFloat(), "the authored file is left alone");
        assertEquals("upload:" + String.join("", java.util.Collections.nCopies(128, "f")), Look.parse(new com.google.gson.JsonParser().parse("{\"cape\":\"upload:" + String.join("", java.util.Collections.nCopies(128, "f")) + "\"}")).cape());
        for (String bad : new String[] {"{\"height\":5}", "{\"height\":\"NaN\"}", "{\"cape\":\"../../x\"}", "{\"cape\":\"upload:abc\"}", "{\"cape\":\"https://x\"}"})
            assertThrows(RuntimeException.class, () -> Look.parse(new com.google.gson.JsonParser().parse(bad)), bad);
        assertTrue(Look.parseAll(new com.google.gson.JsonParser().parse("{\"a\":{\"height\":9}}")).isEmpty(), "a bad look falls back to the authored one");
    }
}
