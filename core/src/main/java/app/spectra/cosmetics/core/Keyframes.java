package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.TreeMap;

/** One channel (position, rotation or scale) of one bone. */
public final class Keyframes {
    /** "pre" is where the stretch before ends, "post" where the one after starts; they differ on a hard cut. */
    private static final class Frame {
        private final Molang.Expr[] pre;
        private final Molang.Expr[] post;
        private final boolean smooth;
        Frame(Molang.Expr[] pre, Molang.Expr[] post, boolean smooth) {
            this.pre = pre;
            this.post = post;
            this.smooth = smooth;
        }
        public Molang.Expr[] pre() { return pre; }
        public Molang.Expr[] post() { return post; }
        public boolean smooth() { return smooth; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Frame)) return false;
            Frame other = (Frame) value;
            return java.util.Objects.equals(pre, other.pre) && java.util.Objects.equals(post, other.post) && java.util.Objects.equals(smooth, other.smooth);
        }
        @Override public int hashCode() { return java.util.Objects.hash(pre, post, smooth); }
}

    private final TreeMap<Float, Frame> frames = new TreeMap<>();

    public static Keyframes parse(JsonElement json) {
        Keyframes out = new Keyframes();
        if (!json.isJsonObject() || json.getAsJsonObject().has("post") || json.getAsJsonObject().has("pre")) {
            out.frames.put(0f, frame(json));
            return out;
        }
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject().entrySet()) {
            out.frames.put(Float.parseFloat(e.getKey()), frame(e.getValue()));
        }
        if (out.frames.isEmpty()) throw new IllegalArgumentException("a channel without keyframes");
        return out;
    }

    private static Frame frame(JsonElement json) {
        if (!json.isJsonObject()) {
            Molang.Expr[] v = vector(json);
            return new Frame(v, v, false);
        }
        JsonObject o = json.getAsJsonObject();
        JsonElement post = o.has("post") ? o.get("post") : o.get("pre");
        JsonElement pre = o.has("pre") ? o.get("pre") : post;
        boolean smooth = o.has("lerp_mode") && o.get("lerp_mode").getAsString().equals("catmullrom");
        return new Frame(vector(pre), vector(post), smooth);
    }

    private static Molang.Expr[] vector(JsonElement json) {
        if (json.isJsonObject()) json = json.getAsJsonObject().get("vector");
        if (json.isJsonArray()) {
            JsonArray a = json.getAsJsonArray();
            return new Molang.Expr[] {expr(a.get(0)), expr(a.get(1)), expr(a.get(2))};
        }
        Molang.Expr all = expr(json);
        return new Molang.Expr[] {all, all, all};
    }

    private static Molang.Expr expr(JsonElement json) {
        return json.getAsJsonPrimitive().isNumber()
                ? Molang.constant(json.getAsFloat())
                : Molang.compile(json.getAsString());
    }

    float lastTime() {
        return frames.lastKey();
    }

    /** Writes the value at {@code time} into out[0..2]. */
    public void sample(float time, Molang.Context c, float[] out) {
        Map.Entry<Float, Frame> from = frames.floorEntry(time);
        Map.Entry<Float, Frame> to = frames.higherEntry(time);
        if (from == null) from = to;
        if (to == null) to = from;

        float span = to.getKey() - from.getKey();
        float t = span <= 0 ? 0 : (time - from.getKey()) / span;
        boolean smooth = span > 0 && (from.getValue().smooth || to.getValue().smooth);
        Map.Entry<Float, Frame> before = smooth ? frames.lowerEntry(from.getKey()) : null;
        Map.Entry<Float, Frame> after = smooth ? frames.higherEntry(to.getKey()) : null;

        for (int i = 0; i < 3; i++) {
            float b = from.getValue().post[i].eval(c);
            if (span <= 0) {
                out[i] = b;
                continue;
            }
            float d = to.getValue().pre[i].eval(c);
            if (!smooth) {
                out[i] = b + (d - b) * t;
                continue;
            }
            float a = before == null ? b : before.getValue().post[i].eval(c);
            float e = after == null ? d : after.getValue().pre[i].eval(c);
            out[i] = 0.5f * (2 * b + (d - a) * t + (2 * a - 5 * b + 4 * d - e) * t * t + (3 * b - a - 3 * d + e) * t * t * t);
        }
    }
}
