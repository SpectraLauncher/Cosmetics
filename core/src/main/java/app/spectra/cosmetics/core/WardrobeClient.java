package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * A scoped cosmetics session, never a Minecraft or Spectra account token. Speaks
 * protocol 2: the service names the outfit of the local player's website wardrobe
 * and the bundle each worn cosmetic is drawn from. A protocol 1 service still works,
 * with the cosmetics this mod bundles.
 */
public final class WardrobeClient implements AutoCloseable {
    public static final int PROTOCOL = 2;
    /** Cosmetic ids: bundled names or website project ids, never paths or addresses. */
    public static final Pattern ID = Pattern.compile("[A-Za-z0-9_]{1,64}");
    public static final Pattern HASH = Pattern.compile("[a-f0-9]{128}");
    private static final int MAX_WEAR = 16, MAX_RESPONSE = 256 * 1024;

    public static final class Outfit {
        public final List<String> wear;
        public final boolean badge;
        /** How the website wardrobe asks for each worn cosmetic to look; absent ones keep their authored look. */
        public final Map<String, Look> looks;
        public Outfit(List<String> wear, boolean badge) { this(wear, badge, Collections.<String, Look>emptyMap()); }
        public Outfit(List<String> wear, boolean badge, Map<String, Look> looks) {
            this.wear = Collections.unmodifiableList(new ArrayList<>(wear)); this.badge = badge;
            Map<String, Look> kept = new HashMap<>();
            for (Map.Entry<String, Look> entry : looks.entrySet()) if (this.wear.contains(entry.getKey())) kept.put(entry.getKey(), entry.getValue());
            this.looks = Collections.unmodifiableMap(kept);
        }
        public Look look(String id) { Look look = looks.get(id); return look == null ? Look.PLAIN : look; }
    }
    private static final class Snapshot {
        final Map<UUID, Outfit> players; final Map<String, Look> own; final List<String> ownWear; final Map<String, String> models; final long expires;
        Snapshot(Map<UUID, Outfit> players, Map<String, Look> own, List<String> ownWear, Map<String, String> models, long expires) {
            this.players = players; this.own = own; this.ownWear = ownWear; this.models = models; this.expires = expires;
        }
    }
    private static final Snapshot EMPTY = new Snapshot(Collections.<UUID, Outfit>emptyMap(), Collections.<String, Look>emptyMap(), null, Collections.<String, String>emptyMap(), 0);
    private final String endpoint, token;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Spectra wardrobe"); thread.setDaemon(true); return thread;
    });
    private volatile Snapshot snapshot = EMPTY;
    /** The local player's outfit outlives the cache: it changes only when the service answers again. */
    private volatile Snapshot own = EMPTY;
    private volatile boolean busy, closed;
    private volatile long nextPoll;
    private int failures;

    public WardrobeClient(String endpoint, String token) {
        URI uri = URI.create(endpoint);
        boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()) || "::1".equals(uri.getHost());
        if (!("https".equals(uri.getScheme()) || (local && "http".equals(uri.getScheme())))
            || uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
            || !uri.getPath().equals("/api/cosmetics")) throw new IllegalArgumentException("Invalid wardrobe endpoint");
        if (!token.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("Invalid cosmetics session");
        this.endpoint = endpoint; this.token = token;
    }

    public Outfit outfit(UUID uuid) {
        Snapshot current = snapshot;
        return System.nanoTime() < current.expires ? current.players.get(uuid) : null;
    }

    /** How the website wardrobe asks for the local player's own cosmetics to look. */
    public Map<String, Look> ownLooks() { return own.own; }

    /** What the local player's website wardrobe holds, or null until a protocol 2 service has said. */
    public List<String> ownWear() { return own.ownWear; }

    /** The hash of the bundle a cosmetic is drawn from, as the service last named it, or null. */
    public String model(String id) {
        String hash = snapshot.models.get(id);
        return hash != null ? hash : own.models.get(id);
    }

    public synchronized void tick(List<UUID> visible, List<String> wear, boolean changed) {
        if (closed || busy || (!changed && System.nanoTime() < nextPoll)) return;
        final List<UUID> requested = new ArrayList<>(new LinkedHashSet<>(visible));
        if (requested.size() > 128) requested.subList(128, requested.size()).clear();
        final List<String> selected = ids(wear);
        busy = true;
        worker.execute(() -> {
            try {
                Snapshot update = exchange(requested, selected);
                if (!closed) { snapshot = update; own = update; }
                failures = 0; nextPoll = System.nanoTime() + 5_000_000_000L;
            } catch (IOException | RuntimeException error) {
                failures = Math.min(failures + 1, 6);
                nextPoll = System.nanoTime() + Math.min(60, 1 << failures) * 1_000_000_000L;
            } finally { busy = false; }
        });
    }

    private static List<String> ids(Iterable<String> wear) {
        List<String> out = new ArrayList<>();
        for (String id : wear) if (id != null && ID.matcher(id).matches() && !out.contains(id) && out.size() < MAX_WEAR) out.add(id);
        return out;
    }

    private static List<String> ids(JsonArray wear) {
        List<String> out = new ArrayList<>();
        for (JsonElement id : wear) out.add(id.isJsonPrimitive() ? id.getAsString() : null);
        return ids(out);
    }

    private Snapshot exchange(List<UUID> players, List<String> selected) throws IOException {
        JsonObject body = new JsonObject(); JsonArray ids = new JsonArray(), wear = new JsonArray();
        for (UUID id : players) ids.add(new com.google.gson.JsonPrimitive(id.toString()));
        for (String id : selected) wear.add(new com.google.gson.JsonPrimitive(id));
        body.addProperty("protocol", PROTOCOL); body.add("players", ids); body.add("wear", wear);
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection = open("/state");
        try {
            connection.setRequestMethod("POST"); connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setFixedLengthStreamingMode(bytes.length);
            try (java.io.OutputStream stream = connection.getOutputStream()) { stream.write(bytes); }
            JsonObject response = new JsonParser().parse(new String(read(connection, MAX_RESPONSE), StandardCharsets.UTF_8)).getAsJsonObject();
            int protocol = response.get("protocol").getAsInt();
            if (protocol != 1 && protocol != 2) throw new IOException("Unknown wardrobe protocol");
            Set<UUID> allowed = new LinkedHashSet<>(players);
            Map<UUID, Outfit> result = new HashMap<>();
            JsonArray rows = response.getAsJsonArray("players");
            if (rows.size() > 128) throw new IOException("Too many outfits");
            for (JsonElement element : rows) {
                JsonObject row = element.getAsJsonObject(); UUID uuid = UUID.fromString(row.get("uuid").getAsString());
                if (!allowed.contains(uuid)) continue;
                result.put(uuid, new Outfit(ids(row.getAsJsonArray("wear")), row.has("badge") && row.get("badge").getAsBoolean(), Look.parseAll(row.get("looks"))));
            }
            long ttl = Math.max(1000, Math.min(30000, response.get("ttl").getAsLong()));
            List<String> ownWear = protocol >= 2 && response.has("wear") ? Collections.unmodifiableList(ids(response.getAsJsonArray("wear"))) : null;
            Map<String, Look> looks = new HashMap<>(Look.parseAll(response.get("looks")));
            looks.keySet().retainAll(ownWear != null ? ownWear : selected);
            Map<String, String> models = new HashMap<>();
            JsonElement named = protocol >= 2 ? response.get("models") : null;
            if (named != null && named.isJsonObject()) for (Map.Entry<String, JsonElement> entry : named.getAsJsonObject().entrySet()) {
                if (models.size() >= 2048 || !ID.matcher(entry.getKey()).matches() || !entry.getValue().isJsonObject()) continue;
                JsonElement hash = entry.getValue().getAsJsonObject().get("sha512");
                if (hash != null && hash.isJsonPrimitive() && HASH.matcher(hash.getAsString()).matches()) models.put(entry.getKey(), hash.getAsString());
            }
            return new Snapshot(Collections.unmodifiableMap(result), Collections.unmodifiableMap(looks), ownWear, Collections.unmodifiableMap(models), System.nanoTime() + ttl * 1_000_000L);
        } finally { connection.disconnect(); }
    }

    /** A file the service keeps for games, by the hash it is named after; at most {@code limit} bytes. */
    byte[] download(String kind, String hash, int limit) throws IOException {
        if (closed || !HASH.matcher(hash).matches() || !("models".equals(kind) || "capes".equals(kind))) throw new IOException("Refusing that file");
        HttpURLConnection connection = open("/" + kind + "/" + hash);
        try { return read(connection, limit); }
        finally { connection.disconnect(); }
    }

    private HttpURLConnection open(String path) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(endpoint + path).toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3000); connection.setReadTimeout(5000);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("User-Agent", "Spectra-Cosmetics/" + PROTOCOL);
        return connection;
    }

    private static byte[] read(HttpURLConnection connection, int limit) throws IOException {
        if (connection.getResponseCode() != 200) throw new IOException("Wardrobe unavailable");
        if (connection.getContentLengthLong() > limit) throw new IOException("Oversized wardrobe response");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (InputStream input = connection.getInputStream()) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > limit) throw new IOException("Oversized wardrobe response");
                output.write(buffer, 0, count);
            }
        }
        return output.toByteArray();
    }

    @Override public synchronized void close() {
        closed = true; snapshot = EMPTY; own = EMPTY; worker.shutdownNow();
    }
}
