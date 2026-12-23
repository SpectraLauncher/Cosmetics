package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Published cosmetics and custom capes, fetched once by the SHA-512 they are named
 * after and kept in a cache folder. A file is used only when its bytes hash to its
 * name, so neither the network nor the folder can swap one; it is only ever read
 * as JSON and PNG, never run. Nothing here blocks the game: a file not fetched yet
 * is null until a background thread has it.
 */
public final class ModelStore implements AutoCloseable {
    /** The website takes bundles of up to 2 MB and cape images of up to 4 MB. */
    public static final int MAX_BUNDLE = 2_500_000, MAX_CAPE = 4 << 20;
    static final Set<String> FILES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "geometry.json", "animations.json", "texture.png", "emissive.png", "channels.json", "variants.json", "particle.json", "particle.png", "cape.json")));
    private static final byte[] PNG = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
    private static final long RETRY_NANOS = 60_000_000_000L;

    /** One published cosmetic: its slot and its files, JSON as UTF-8 and pictures as PNG bytes. */
    public static final class Bundle {
        public final String slot;
        private final Map<String, byte[]> files;
        Bundle(String slot, Map<String, byte[]> files) { this.slot = slot; this.files = files; }
        public Map<String, byte[]> files() { return files; }

        /** The PNG of a cape design: the chosen preset, or the first when it is not there. */
        public byte[] capeTexture(String preset) {
            byte[] json = files.get("cape.json");
            if (json == null) return files.get("texture.png");
            JsonArray presets = new JsonParser().parse(new String(json, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("presets");
            byte[] first = null;
            for (JsonElement element : presets) {
                JsonObject entry = element.getAsJsonObject();
                byte[] picture = png(entry.get("texture"));
                if (first == null) first = picture;
                if (entry.get("id").getAsString().equals(preset)) return picture;
            }
            return first;
        }

        /** Refuses anything that is not a format 1 bundle of known files. */
        public static Bundle parse(byte[] content) throws IOException {
            try {
                JsonObject root = new JsonParser().parse(new String(content, StandardCharsets.UTF_8)).getAsJsonObject();
                if (root.get("format").getAsInt() != 1) throw new IOException("unsupported bundle format");
                String slot = root.get("slot").getAsString();
                if (!slot.matches("[a-z]{1,16}")) throw new IOException("bad slot");
                Map<String, byte[]> files = new HashMap<>();
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("files").entrySet()) {
                    String name = entry.getKey();
                    if (!FILES.contains(name)) continue;
                    files.put(name, name.endsWith(".png") ? png(entry.getValue()) : entry.getValue().toString().getBytes(StandardCharsets.UTF_8));
                }
                if (!files.containsKey("geometry.json") && !files.containsKey("particle.json") && !"cloak".equals(slot)) throw new IOException("bundle has no model");
                return new Bundle(slot, Collections.unmodifiableMap(files));
            } catch (RuntimeException malformed) { throw new IOException("malformed bundle", malformed); }
        }

        private static byte[] png(JsonElement value) {
            byte[] bytes = Base64.getDecoder().decode(value.getAsString());
            if (bytes.length > MAX_CAPE || !isPng(bytes)) throw new IllegalArgumentException("not a PNG");
            return bytes;
        }
    }

    private final Path folder;
    private final WardrobeClient client;
    private final Map<String, Bundle> bundles = new ConcurrentHashMap<>();
    private final Map<String, byte[]> capes = new ConcurrentHashMap<>();
    private final Map<String, Long> failed = new ConcurrentHashMap<>();
    private final Set<String> pending = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Spectra models"); thread.setDaemon(true); return thread;
    });
    private volatile boolean closed;

    /** Without a client only what the folder already holds is found, as when the game is offline. */
    public ModelStore(Path folder, WardrobeClient client) { this.folder = folder; this.client = client; }

    /** The bundle named by this hash, or null while it is fetched, or when it could not be. */
    public Bundle bundle(String sha512) {
        Bundle known = bundles.get(sha512);
        if (known == null) fetch("models", sha512, MAX_BUNDLE);
        return known;
    }

    /** A custom cape image named by this hash, or null while it is fetched, or when it could not be. */
    public byte[] cape(String sha512) {
        byte[] known = capes.get(sha512);
        if (known == null) fetch("capes", sha512, MAX_CAPE);
        return known;
    }

    /** Whether anything asked for is still being fetched. */
    public boolean busy() { return !pending.isEmpty(); }

    private void fetch(String kind, String hash, int limit) {
        String key = kind + "/" + hash;
        Long retry = failed.get(key);
        if (closed || !WardrobeClient.HASH.matcher(hash).matches() || (retry != null && System.nanoTime() < retry) || !pending.add(key)) return;
        worker.execute(() -> {
            try {
                byte[] content = cached(kind, hash);
                if (content == null) {
                    if (client == null) throw new IOException("offline");
                    content = client.download(kind, hash, limit);
                    if (!hash.equals(sha512(content))) throw new IOException("hash mismatch");
                    store(kind, hash, content);
                }
                if ("models".equals(kind)) bundles.put(hash, Bundle.parse(content));
                else if (isPng(content)) capes.put(hash, content);
                else throw new IOException("not a PNG");
                failed.remove(key);
            } catch (IOException | RuntimeException error) {
                failed.put(key, System.nanoTime() + RETRY_NANOS);
            } finally { pending.remove(key); }
        });
    }

    private Path file(String kind, String hash) {
        return folder.resolve(hash + ("models".equals(kind) ? ".spectra-cosmetic" : ".png"));
    }

    /** A cached copy, or null; one that no longer matches its name is removed. */
    private byte[] cached(String kind, String hash) throws IOException {
        Path path = file(kind, hash);
        if (!Files.isRegularFile(path)) return null;
        if (Files.size(path) > MAX_CAPE) { Files.deleteIfExists(path); return null; }
        byte[] content = Files.readAllBytes(path);
        if (hash.equals(sha512(content))) return content;
        Files.deleteIfExists(path);
        return null;
    }

    /** Written beside and moved into place, so another game sharing the folder never reads half a file. */
    private void store(String kind, String hash, byte[] content) throws IOException {
        Files.createDirectories(folder);
        Path temporary = folder.resolve(hash + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.write(temporary, content);
            Files.move(temporary, file(kind, hash), StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }

    static String sha512(byte[] content) {
        try {
            StringBuilder hex = new StringBuilder(128);
            for (byte b : MessageDigest.getInstance("SHA-512").digest(content)) hex.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    static boolean isPng(byte[] bytes) {
        if (bytes.length < 24) return false;
        for (int i = 0; i < PNG.length; i++) if (bytes[i] != PNG[i]) return false;
        return true;
    }

    /** The size a PNG says it is, from its header. */
    public static int[] pngSize(byte[] png) {
        if (!isPng(png)) throw new IllegalArgumentException("not a PNG");
        return new int[] { int32(png, 16), int32(png, 20) };
    }

    private static int int32(byte[] b, int at) {
        return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
    }

    /** Cape textures come in these layouts, as on the website: the box of a 10×16×1 cape at any whole scale. */
    private static final int[][] CAPE_LAYOUTS = {{22, 17}, {64, 32}, {46, 22}};

    /**
     * The cape texture laid out as the game's own 64x32 cape texture, at the scale it was
     * drawn (2048 wide at most), so the game draws it: its sway, its elytra. Null when it
     * has none of the cape layouts.
     */
    public static byte[] vanillaCape(byte[] png) throws IOException {
        int[] size = pngSize(png);
        for (int[] layout : CAPE_LAYOUTS) {
            int scale = size[0] / layout[0];
            if (scale < 1 || size[0] != layout[0] * scale || size[1] != layout[1] * scale) continue;
            if (layout[0] == 64 && scale <= 32) return png;
            Png from = Png.read(png);
            int fit = Math.min(scale, 32), width = 64 * fit;
            int[] out = new int[width * 32 * fit];
            for (int y = 0; y < Math.min(layout[1], 32) * fit; y++)
                for (int x = 0; x < layout[0] * fit; x++) out[y * width + x] = from.pixels[y * scale / fit * from.width + x * scale / fit];
            if (layout[0] == 22) elytra(from.pixels, from.width, scale, out, width, fit);
            return new Png(width, 32 * fit, out).write();
        }
        return null;
    }

    /**
     * A cape drawn without wings gets the game's elytra texture made from it: the 10x20x2
     * wing box at (22, 0), its broad faces the cape's outer side stretched to 20 tall, the
     * rest the cape's edge.
     */
    private static void elytra(int[] cape, int capeWidth, int scale, int[] out, int width, int fit) {
        for (int y = 0; y < 22 * fit; y++) {
            for (int x = 0; x < 24 * fit; x++) {
                int u = x / fit, v = y / fit, sx, sy;
                boolean face = v >= 2 && (u >= 2 && u < 12 || u >= 14);
                if (face) {
                    // Pixels within the face, mirrored on the back so both read the same way.
                    int fx = u >= 14 ? 9 - (x - 14 * fit) * 10 / (10 * fit) : (x - 2 * fit) * 10 / (10 * fit);
                    int fy = (y - 2 * fit) * 16 / (20 * fit);
                    sx = (1 + fx) * scale + (x % fit) * scale / fit; sy = (1 + fy) * scale + (y % fit) * scale / fit;
                } else { sx = 0; sy = scale + Math.min(v, 15) * scale; }
                out[y * width + 22 * fit + x] = cape[Math.min(sy, 17 * scale - 1) * capeWidth + Math.min(sx, 22 * scale - 1)];
            }
        }
    }

    /**
     * A model for a cape texture: a 10×16×1 box hanging from the shoulders, its outer
     * side towards the back. Null when the texture has none of the cape layouts.
     */
    public static String capeGeometry(int width, int height) {
        for (int[] layout : CAPE_LAYOUTS) {
            int scale = width / layout[0];
            if (scale < 1 || scale > 64 || width != layout[0] * scale || height != layout[1] * scale) continue;
            return "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{\"identifier\":\"geometry.spectra_cape\",\"texture_width\":" + layout[0]
                + ",\"texture_height\":" + layout[1] + "},\"bones\":[{\"name\":\"body\",\"pivot\":[0,24,0]},"
                + "{\"name\":\"cape\",\"parent\":\"body\",\"pivot\":[0,24,2.5],\"rotation\":[0,180,0],\"cubes\":[{\"origin\":[-5,8,2],\"size\":[10,16,1],\"uv\":[0,0]}]}]}]}";
        }
        return null;
    }

    @Override public void close() { closed = true; worker.shutdownNow(); }

    /** For tests: waits until nothing is being fetched. */
    void await(long millis) throws InterruptedException {
        long end = System.currentTimeMillis() + millis;
        while (busy() && System.currentTimeMillis() < end) Thread.sleep(5);
    }

    List<String> failures() { return new java.util.ArrayList<>(failed.keySet()); }
}
