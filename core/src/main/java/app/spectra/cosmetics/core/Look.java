package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * How a player chose to wear a cosmetic on the Spectra website, as instructions
 * that need no knowledge of the cosmetic: move a color layer from its authored
 * average to another color, hide bones, drop the glow, draw an outline, hang it
 * on the other side, raise or lower it, or pick a cape design. Kept in step with
 * Spectra-Web's decoration-options.ts and the game looks of its cosmetics.ts.
 */
public final class Look {
    public static final Look PLAIN = new Look(Collections.<Shift>emptyList(), null, Collections.<String>emptySet(), true, -1, false, 0, null);
    /** A cape design: a preset of the cape's bundle, or the hash of the player's own upload. */
    public static final java.util.regex.Pattern CAPE = java.util.regex.Pattern.compile("[a-z0-9][a-z0-9-]{0,31}|upload:[a-f0-9]{128}");
    /** Pixels each cube grows by to make its outline. */
    public static final float OUTLINE_WIDTH = 0.2f;

    public enum Layer { BASE, GLOW, PARTICLES }

    /** Moves colors the way {@code from} moves to {@code to}: hue offset, saturation and brightness scaled. */
    public static final class Shift {
        public final Layer layer;
        final float dh, ss, sv, ts, tv;
        final boolean greyFrom, darkFrom;

        Shift(Layer layer, int from, int to) {
            this.layer = layer;
            float[] f = hsv(from), t = hsv(to);
            dh = t[0] - f[0]; ts = t[1]; tv = t[2];
            greyFrom = f[1] <= 0.02f; darkFrom = f[2] <= 0.02f;
            ss = greyFrom ? 0 : t[1] / f[1]; sv = darkFrom ? 0 : t[2] / f[2];
        }

        /** ARGB in, ARGB out; alpha is kept. */
        public int apply(int argb) {
            float[] c = hsv(argb);
            float h = c[0] + dh; h -= (float) Math.floor(h);
            float s = clamp(greyFrom ? ts : c[1] * ss), v = clamp(darkFrom ? tv : c[2] * sv);
            return argb & 0xff000000 | rgb(h, s, v);
        }
    }

    private final List<Shift> colors;
    /** Colors for the {@code color_<n>} channels, in channel order, or null for the defaults. */
    private final int[] tints;
    private final Set<String> hidden;
    private final boolean glow;
    private final int outline;
    private final boolean mirror;
    /** Pixels the whole model is raised by; negative lowers it. */
    private final float height;
    private final String cape;
    private final String key;

    private Look(List<Shift> colors, int[] tints, Set<String> hidden, boolean glow, int outline, boolean mirror, float height, String cape) {
        this.colors = colors; this.tints = tints; this.hidden = hidden; this.glow = glow; this.outline = outline; this.mirror = mirror;
        this.height = height; this.cape = cape;
        this.key = colors.isEmpty() && tints == null && hidden.isEmpty() && glow && outline < 0 && !mirror && height == 0 && cape == null ? "" : null;
    }

    /** Refuses anything malformed rather than guess, so a bad response never changes how a cosmetic looks. */
    public static Look parse(JsonElement json) {
        if (json == null || !json.isJsonObject()) return PLAIN;
        JsonObject o = json.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : o.entrySet())
            if (!entry.getKey().matches("colors|tints|hide|glow|outline|mirror|height|cape")) throw new IllegalArgumentException("unknown look option " + entry.getKey());
        List<Shift> colors = new ArrayList<>();
        if (o.has("colors")) {
            JsonArray list = o.getAsJsonArray("colors");
            if (list.size() > 8) throw new IllegalArgumentException("too many colors");
            for (JsonElement element : list) {
                JsonObject color = element.getAsJsonObject();
                Layer layer = Layer.valueOf(color.get("layer").getAsString().toUpperCase(java.util.Locale.ROOT));
                for (Shift other : colors) if (other.layer == layer) throw new IllegalArgumentException("two colors for one layer");
                colors.add(new Shift(layer, hex(color.get("from")), hex(color.get("to"))));
            }
        }
        int[] tints = null;
        if (o.has("tints")) {
            JsonArray list = o.getAsJsonArray("tints");
            if (list.size() > MAX_CHANNELS) throw new IllegalArgumentException("too many tint channels");
            tints = new int[list.size()];
            for (int i = 0; i < tints.length; i++) tints[i] = hex(list.get(i));
        }
        Set<String> hidden = new TreeSet<>();
        if (o.has("hide")) {
            JsonArray list = o.getAsJsonArray("hide");
            if (list.size() > 64) throw new IllegalArgumentException("too many hidden bones");
            for (JsonElement name : list) hidden.add(name.getAsString());
        }
        boolean glow = !o.has("glow") || o.get("glow").getAsBoolean();
        int outline = o.has("outline") ? hex(o.get("outline")) : -1;
        boolean mirror = o.has("mirror") && o.get("mirror").getAsBoolean();
        float height = o.has("height") ? o.get("height").getAsFloat() : 0;
        if (!(Math.abs(height) <= 4)) throw new IllegalArgumentException("height out of range");
        String cape = o.has("cape") ? o.get("cape").getAsString() : null;
        if (cape != null && !CAPE.matcher(cape).matches()) throw new IllegalArgumentException("bad cape design");
        return new Look(Collections.unmodifiableList(colors), tints, Collections.unmodifiableSet(hidden), glow, outline, mirror, height, cape);
    }

    /** Parses one look per cosmetic id; a malformed entry falls back to the authored look. */
    public static Map<String, Look> parseAll(JsonElement json) {
        Map<String, Look> looks = new LinkedHashMap<>();
        if (json == null || !json.isJsonObject()) return looks;
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
            try {
                Look look = parse(entry.getValue());
                if (!look.isPlain()) looks.put(entry.getKey(), look);
            } catch (RuntimeException ignored) { /* the authored look */ }
        }
        return looks;
    }

    public boolean isPlain() { return "".equals(key); }
    public boolean glow() { return glow; }
    public boolean hasOutline() { return outline >= 0; }
    public int outline() { return outline; }
    public float height() { return height; }
    /** The chosen cape design, or null for the cape's first. */
    public String cape() { return cape; }

    public Shift shift(Layer layer) {
        for (Shift shift : colors) if (shift.layer == layer) return shift;
        return null;
    }

    /** Distinguishes cached copies of a cosmetic; equal looks share one. */
    public String key() {
        if (key != null) return key;
        StringBuilder out = new StringBuilder();
        for (Shift shift : colors) out.append(shift.layer).append(shift.dh).append(':').append(shift.ss).append(':').append(shift.sv).append(':').append(shift.ts).append(':').append(shift.tv).append(';');
        out.append(java.util.Arrays.toString(tints)).append(hidden).append(glow).append(outline).append(mirror).append(height).append(cape);
        return out.toString();
    }

    @Override public boolean equals(Object other) { return other instanceof Look && key().equals(((Look) other).key()); }
    @Override public int hashCode() { return key().hashCode(); }

    /** The geometry with hidden bones removed and, when asked, hung on the other side and raised. */
    public JsonObject geometry(JsonObject file) {
        if (hidden.isEmpty() && !mirror && height == 0) return file;
        JsonObject copy = new JsonParser().parse(file.toString()).getAsJsonObject();
        JsonObject geometry = copy.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonArray bones = geometry.getAsJsonArray("bones");
        Map<String, String> parents = new LinkedHashMap<>();
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            if (bone.has("parent")) parents.put(bone.get("name").getAsString(), bone.get("parent").getAsString());
        }
        JsonArray kept = new JsonArray();
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            String name = bone.get("name").getAsString();
            if (under(name, hidden, parents)) continue;
            if (mirror && Part.ofBone(top(name, parents)) == null && Part.ofBone(name) == null) mirror(bone);
            if (height != 0) raise(bone, height);
            kept.add(bone);
        }
        geometry.add("bones", kept);
        return copy;
    }

    private static boolean under(String name, Set<String> names, Map<String, String> parents) {
        Set<String> seen = new HashSet<>();
        for (String at = name; at != null && seen.add(at); at = parents.get(at)) if (names.contains(at)) return true;
        return false;
    }

    private static String top(String name, Map<String, String> parents) {
        Set<String> seen = new HashSet<>();
        String at = name;
        while (parents.containsKey(at) && seen.add(at)) {
            if (Part.ofBone(at) != null) return at;
            at = parents.get(at);
        }
        return at;
    }

    /** Reflects a bone across the player's middle; Bedrock coordinates are absolute, so children reflect the same way. */
    private static void mirror(JsonObject bone) {
        boolean boneMirror = bone.has("mirror") && bone.get("mirror").getAsBoolean();
        negateX(bone, "pivot");
        turnBack(bone);
        if (!bone.has("cubes")) return;
        for (JsonElement element : bone.getAsJsonArray("cubes")) {
            JsonObject cube = element.getAsJsonObject();
            JsonArray origin = cube.getAsJsonArray("origin"), size = cube.getAsJsonArray("size");
            if (origin != null) cube.add("origin", with(origin, 0, -(origin.get(0).getAsFloat() + (size == null ? 0 : size.get(0).getAsFloat()))));
            negateX(cube, "pivot");
            turnBack(cube);
            cube.addProperty("mirror", !(cube.has("mirror") ? cube.get("mirror").getAsBoolean() : boneMirror));
        }
    }

    /** Moves every point of a bone up; done to all bones, it moves the model as a whole. */
    private static void raise(JsonObject bone, float by) {
        addY(bone, "pivot", by);
        if (!bone.has("cubes")) return;
        for (JsonElement element : bone.getAsJsonArray("cubes")) {
            addY(element.getAsJsonObject(), "origin", by);
            addY(element.getAsJsonObject(), "pivot", by);
        }
    }

    private static void addY(JsonObject o, String key, float by) {
        if (o.has(key)) o.add(key, with(o.getAsJsonArray(key), 1, o.getAsJsonArray(key).get(1).getAsFloat() + by));
    }

    private static void negateX(JsonObject o, String key) {
        if (o.has(key)) o.add(key, with(o.getAsJsonArray(key), 0, -o.getAsJsonArray(key).get(0).getAsFloat()));
    }

    private static void turnBack(JsonObject o) {
        if (!o.has("rotation")) return;
        JsonArray r = o.getAsJsonArray("rotation");
        r = with(r, 1, -r.get(1).getAsFloat());
        o.add("rotation", with(r, 2, -r.get(2).getAsFloat()));
    }

    /** A copy with one number replaced; the oldest Gson the games ship has no JsonArray.set. */
    private static JsonArray with(JsonArray array, int index, float value) {
        JsonArray out = new JsonArray();
        for (int i = 0; i < array.size(); i++) out.add(i == index ? new JsonPrimitive(value) : array.get(i));
        return out;
    }

    /** The texture with its base and glow layers recolored; the emissive mask decides which is which. */
    public byte[] texture(byte[] png, byte[] emissive) throws IOException {
        Shift base = shift(Layer.BASE), light = shift(Layer.GLOW);
        if (base == null && light == null) return png;
        Png image = Png.read(png), mask = emissive == null ? null : Png.read(emissive);
        boolean masked = mask != null && mask.width == image.width && mask.height == image.height;
        int[] out = image.pixels.clone();
        for (int i = 0; i < out.length; i++) {
            if (out[i] >>> 24 == 0) continue;
            Shift shift = masked && mask.pixels[i] >>> 24 >= 128 ? light : base;
            if (shift != null) out[i] = shift.apply(out[i]);
        }
        return new Png(image.width, image.height, out).write();
    }

    public static final int MAX_CHANNELS = 4;

    /** Channel colors: the chosen ones where given, otherwise the defaults from channels.json. */
    public int[] tints(int[] defaults) {
        int[] out = defaults.clone();
        if (tints != null) for (int i = 0; i < Math.min(out.length, tints.length); i++) out[i] = tints[i];
        return out;
    }

    /** Reads a channels.json: one default color per channel, in channel order. */
    public static int[] channelDefaults(JsonElement json) {
        if (json == null || !json.isJsonArray()) return new int[0];
        JsonArray list = json.getAsJsonArray();
        if (list.size() > MAX_CHANNELS) throw new IllegalArgumentException("too many tint channels");
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = hex(list.get(i).getAsJsonObject().get("default"));
        return out;
    }

    /**
     * Multiplies every texel of each channel by that channel's color; white becomes the color
     * exactly. {@code map} comes from {@link Model#channelMap}. Kept in step with bedrock.ts bakeTints.
     */
    public static byte[] tint(byte[] png, Model model, int[] colors) throws IOException {
        if (colors.length == 0) return png;
        Png image = Png.read(png);
        int[] map = model.channelMap(image.width, image.height), out = image.pixels.clone();
        for (int i = 0; i < out.length; i++) {
            int channel = map[i];
            if (channel < 0 || channel >= colors.length) continue;
            int c = colors[channel], p = out[i];
            int r = ((p >> 16 & 255) * (c >> 16 & 255) + 127) / 255, g = ((p >> 8 & 255) * (c >> 8 & 255) + 127) / 255, b = ((p & 255) * (c & 255) + 127) / 255;
            out[i] = p & 0xff000000 | r << 16 | g << 8 | b;
        }
        return new Png(image.width, image.height, out).write();
    }

    /** The emissive overlay in its chosen glow color. */
    public byte[] emissive(byte[] png) throws IOException {
        Shift light = shift(Layer.GLOW);
        if (light == null) return png;
        Png image = Png.read(png);
        int[] out = image.pixels.clone();
        for (int i = 0; i < out.length; i++) if (out[i] >>> 24 != 0) out[i] = light.apply(out[i]);
        return new Png(image.width, image.height, out).write();
    }

    /** One flat color: an outline hull's UVs may land anywhere on it. */
    public byte[] outlineTexture() {
        int[] pixels = new int[16 * 16];
        java.util.Arrays.fill(pixels, 0xff000000 | outline);
        return new Png(16, 16, pixels).write();
    }

    private static int hex(JsonElement value) {
        String text = value.getAsString();
        if (!text.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("bad color " + text);
        return Integer.parseInt(text.substring(1), 16);
    }

    private static float clamp(float value) { return Math.max(0, Math.min(1, value)); }

    static float[] hsv(int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = d == 0 ? 0 : max == r ? ((g - b) / d + 6) % 6 : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
        return new float[] {h / 6, max == 0 ? 0 : d / max, max};
    }

    static int rgb(float h, float s, float v) {
        int i = (int) Math.floor(h * 6);
        float f = h * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        float r, g, b;
        switch (((i % 6) + 6) % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q;
        }
        return Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }
}
