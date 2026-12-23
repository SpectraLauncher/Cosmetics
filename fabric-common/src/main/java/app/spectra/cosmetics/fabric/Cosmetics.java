package app.spectra.cosmetics.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;
import app.spectra.cosmetics.core.Look;
import app.spectra.cosmetics.core.ModelStore;
import app.spectra.cosmetics.core.WardrobeClient;

/**
 * Who wears what. The launcher writes config/spectra-cosmetics.json, read again
 * whenever it or a folder in config/spectra-cosmetics/ changes. Once the wardrobe
 * service answers, the local player wears their website wardrobe instead of the
 * file's list, and everyone's published cosmetics are fetched by hash into
 * spectra-cosmetics-cache/. A folder in config/spectra-cosmetics/ still wins, so a
 * cosmetic can be edited while the game runs.
 */
public final class Cosmetics {
    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger("Spectra Cosmetics");
    private static final boolean SELF_TEST = Boolean.getBoolean("spectra.cosmetics.selftest");
    private static final String DEFAULT = "{\"wear\":[\"crystal_crown\",\"moth_wings\",\"fox_tail\",\"wisp\"],\"everyone\":false}\n";

    private static final Map<Object, Worn> WORN = new WeakHashMap<>();
    private static List<Cosmetic> equipped = java.util.Collections.emptyList();
    private static boolean everyone;
    private static boolean broken;
    private static long seen = -1;
    private static int ticks;
    private static int renderCount;
    private static long particleQuads;
    private static WardrobeClient network;
    private static ModelStore models;
    private static String networkKey;
    private static boolean networkChanged;
    /** Other players' cosmetics, one copy per id, bundle and look. */
    private static final Map<String, Cosmetic> SHARED = new HashMap<>();
    /** Copies that could not be made; tried again when the shared copies are next forgotten. */
    private static final Set<String> BROKEN = new HashSet<>();
    private static final int MAX_SHARED = 48;
    private static Path wornFolder;
    private static List<String> wornIds = java.util.Collections.emptyList();
    /** What the local outfit was loaded from, to load it again when that changes. */
    private static String ownState = "";
    /** The local outfit waits for a file being fetched. */
    private static boolean waiting;
    /** Looks from the config file, for modelling without the service; they win over the website wardrobe. */
    private static Map<String, Look> localLooks = java.util.Collections.emptyMap();
    /** Bundle hashes the launcher knew, so a cached published cosmetic is worn offline too. */
    private static Map<String, String> localModels = java.util.Collections.emptyMap();
    static int renderCount() { return renderCount; }
    static void rendered() { if (SELF_TEST) renderCount++; }
    static void particlesRendered(int count) { if (SELF_TEST) particleQuads += count; }
    static long particleQuads() { return particleQuads; }

    private Cosmetics() {}

    static boolean broken() {
        return broken;
    }

    /** A cosmetic must never take the game down with it. */
    public static void fail(String what, Throwable t) {
        broken = true;
        LOG.log(java.util.logging.Level.SEVERE, "Cosmetics are off until the next restart: " + what + " failed", t);
    }

    /**
     * The texture of the cape this player wears from here, to stand for their own cape
     * (and the one any other mod gives them), or null to leave theirs alone.
     */
    public static Object cape(Object player) {
        if (broken) return null;
        Worn worn = WORN.get(player);
        Platform.Texture cape = worn == null ? null : worn.cape();
        return cape == null ? null : cape.id();
    }

    static Worn wornBy(Object player) {
        List<Cosmetic> selection = equipped;
        if (!everyone && !Platform.isLocal(player)) {
            WardrobeClient.Outfit outfit = network == null ? null : network.outfit(Platform.uuid(player));
            if (outfit == null || outfit.wear.isEmpty()) return Worn.NOTHING;
            selection = new ArrayList<>();
            for (String id : outfit.wear) {
                Look look = outfit.look(id);
                String key = id + "|" + source(id, look) + "|" + look.key();
                Cosmetic cosmetic = SHARED.get(key);
                if (cosmetic == null && !BROKEN.contains(key)) {
                    try { cosmetic = remote(id, look, "shared"); }
                    catch (IOException | RuntimeException e) { BROKEN.add(key); LOG.warning("Cannot draw " + id + ": " + e); }
                    if (cosmetic != null) SHARED.put(key, cosmetic);
                }
                if (cosmetic != null) selection.add(cosmetic);
            }
        }
        Worn worn = WORN.get(player);
        if (worn == null || !worn.matches(selection)) { worn = new Worn(player, selection); WORN.put(player, worn); }
        return worn;
    }

    /** The bundle a cosmetic is drawn from, or "jar" for the copy this mod bundles while there is none yet. */
    private static String source(String id, Look look) {
        String hash = hash(id);
        if (hash == null || models == null || models.bundle(hash) == null) return "jar";
        String cape = look.cape();
        return cape != null && cape.startsWith("upload:") && models.cape(cape.substring(7)) == null ? "jar" : hash;
    }

    private static String hash(String id) {
        String hash = network == null ? null : network.model(id);
        return hash != null ? hash : localModels.get(id);
    }

    /**
     * A cosmetic from its published bundle, or else the copy this mod bundles; null
     * while neither is there, as for a new cosmetic whose bundle is being fetched.
     */
    private static Cosmetic remote(String id, Look look, String owner) throws IOException {
        String hash = hash(id), source = source(id, look);
        if (!"jar".equals(source)) {
            String cape = look.cape();
            byte[] upload = cape != null && cape.startsWith("upload:") ? models.cape(cape.substring(7)) : null;
            return Cosmetic.published(id, owner + "_" + hash.substring(0, 20), models.bundle(hash), look, upload);
        }
        if (Cosmetic.class.getResource("/cosmetics/" + id + "/geometry.json") == null && Cosmetic.class.getResource("/cosmetics/" + id + "/particle.json") == null) return null;
        return "own".equals(owner) ? Cosmetic.load(id, wornFolder.resolve(id), look) : Cosmetic.bundled(id, look);
    }

    public static boolean hasBadge(Object player) {
        if (!Platform.isPlayer(player) || Platform.invisible(player) || Platform.spectator(player)) return false;
        if (Platform.isLocal(player)) return Boolean.getBoolean("spectra.cosmetics.launcher");
        WardrobeClient.Outfit outfit = network == null ? null : network.outfit(Platform.uuid(player));
        return outfit != null && outfit.badge;
    }

    public static void tick(Object game) {
        if (broken) {
            if (SELF_TEST) throw new IllegalStateException("Cosmetics failed during the self-test");
            return;
        }
        try {
            if (ticks++ % 20 == 0) {
                reloadIfChanged(Platform.configDirectory(game));
                // A file the local outfit waited for has arrived.
                if (waiting && !models.busy() && wornFolder != null) apply(wornFolder, wornIds);
            }
            if (Platform.canTick(game)) {
                // Between frames, so nothing queued for drawing still refers to a released texture.
                if (SHARED.size() > MAX_SHARED) forgetShared();
                List<java.util.UUID> players = new ArrayList<>();
                for (Object player : Platform.players(game)) { players.add(Platform.uuid(player)); wornBy(player).tick(player); }
                if (network != null) {
                    List<String> ids = new ArrayList<>(); for (Cosmetic cosmetic : equipped) ids.add(cosmetic.id());
                    network.tick(players, ids, networkChanged); networkChanged = false;
                    // The website wardrobe changed the local outfit, or how it looks: load it again.
                    if (!ownState().equals(ownState) && wornFolder != null) apply(wornFolder, wornIds);
                }
            }
            if (SELF_TEST) Class.forName("app.spectra.cosmetics.fabric.SelfTest").getMethod("tick", Object.class).invoke(null, game);
        } catch (Throwable t) {
            fail("the update", t);
        }
    }

    private static void reloadIfChanged(Path config) throws IOException {
        Path file = config.resolve("spectra-cosmetics.json");
        Path folder = config.resolve("spectra-cosmetics");
        if (!Files.exists(file)) {
            Files.createDirectories(config);
            Files.write(file, DEFAULT.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        long stamp = Files.getLastModifiedTime(file).toMillis();
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.walk(folder, 2)) {
                for (Path p : (Iterable<Path>) files::iterator) stamp = stamp * 31 + Files.getLastModifiedTime(p).toMillis();
            }
        }
        if (stamp == seen) return;
        seen = stamp;
        try {
            JsonObject json = new JsonParser().parse(new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            configureNetwork(json.getAsJsonObject("network"), config.resolveSibling("spectra-cosmetics-cache"));
            everyone = json.has("everyone") && json.get("everyone").getAsBoolean();
            localLooks = Look.parseAll(json.get("looks"));
            localModels = hashes(json.get("models"));
            List<String> ids = new ArrayList<>();
            JsonArray wear = json.getAsJsonArray("wear");
            if (wear != null) wear.forEach(e -> ids.add(e.getAsString()));
            apply(folder, ids);
        } catch (RuntimeException e) {
            LOG.warning("spectra-cosmetics.json could not be read: " + e);
        }
    }

    private static Map<String, String> hashes(JsonElement json) {
        Map<String, String> out = new HashMap<>();
        if (json != null && json.isJsonObject()) for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
            String hash = entry.getValue().isJsonPrimitive() ? entry.getValue().getAsString() : "";
            if (WardrobeClient.ID.matcher(entry.getKey()).matches() && WardrobeClient.HASH.matcher(hash).matches()) out.put(entry.getKey(), hash);
        }
        return out;
    }

    /**
     * What the local player wears: their website wardrobe once the service has said,
     * else the file's list, and either way the cosmetics kept in the config folder.
     */
    private static List<String> ownIds() {
        List<String> remote = network == null ? null : network.ownWear();
        List<String> ids = new ArrayList<>();
        for (String id : remote != null ? remote : wornIds) if (WardrobeClient.ID.matcher(id).matches() && !ids.contains(id)) ids.add(id);
        if (remote != null && wornFolder != null) for (String id : wornIds)
            if (WardrobeClient.ID.matcher(id).matches() && !ids.contains(id) && Files.isDirectory(wornFolder.resolve(id))) ids.add(id);
        return ids;
    }

    private static String ownState() {
        StringBuilder state = new StringBuilder();
        Map<String, Look> remote = network == null ? java.util.Collections.<String, Look>emptyMap() : network.ownLooks();
        for (String id : ownIds()) {
            Look look = remote.get(id);
            state.append(id).append('@').append(hash(id)).append('=').append(look == null ? "" : look.key()).append(';');
        }
        return state.toString();
    }

    private static void apply(Path folder, List<String> ids) {
        equipped.forEach(Cosmetic::release);
        wornFolder = folder; wornIds = new ArrayList<>(ids);
        ownState = ownState();
        // The file's looks are the launcher's copy for playing offline; the website's answer wins.
        Map<String, Look> looks = new HashMap<>(localLooks);
        if (network != null) looks.putAll(network.ownLooks());
        List<Cosmetic> loaded = new ArrayList<>();
        for (String id : ownIds()) {
            try {
                Look look = looks.get(id);
                if (look == null) look = Look.PLAIN;
                Cosmetic cosmetic = Files.isDirectory(folder.resolve(id)) ? Cosmetic.load(id, folder.resolve(id), look) : remote(id, look, "own");
                if (cosmetic != null) loaded.add(cosmetic);
            } catch (IOException | RuntimeException e) {
                LOG.warning("Skipping " + id + ": " + e);
                say("§c" + id + ": " + e.getMessage());
            }
        }
        waiting = models != null && models.busy();
        equipped = java.util.Collections.unmodifiableList(loaded);
        WORN.clear();
        networkChanged = true;
        LOG.info("Wearing " + equipped.stream().map(Cosmetic::id).collect(java.util.stream.Collectors.toList()));
        say("Wearing " + String.join(", ", equipped.stream().map(Cosmetic::id).collect(java.util.stream.Collectors.toList())));
    }

    /** Every player looks their cosmetics up again on the next frame. */
    private static void forgetShared() {
        WORN.clear();
        SHARED.values().forEach(Cosmetic::release);
        SHARED.clear();
        BROKEN.clear();
    }

    private static void configureNetwork(JsonObject settings, Path cache) {
        String key = settings == null ? "" : settings.toString();
        if (key.equals(networkKey)) return;
        networkKey = key;
        if (network != null) network.close(); network = null;
        if (models != null) models.close();
        // Another account's outfit is not shown a moment longer.
        forgetShared();
        ownState = "";
        if (settings != null) {
            try { network = new WardrobeClient(settings.get("endpoint").getAsString(), settings.get("token").getAsString()); }
            catch (RuntimeException error) { LOG.warning("Ignoring invalid cosmetics connection settings"); }
        }
        models = new ModelStore(cache, network);
    }

    /** So whoever is modelling sees what a save did without leaving the game. */
    private static void say(String message) {
        Platform.say("[Cosmetics] " + message);
    }
}
