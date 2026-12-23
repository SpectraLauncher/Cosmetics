package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Bedrock geometry, turned into quads in the game's model space: pixels,
 * y down, the neck at the origin. Bedrock's y goes up from the feet, so a
 * point becomes (x, 24 - y, z) and rotations keep their sign.
 */
public final class Model {
    public static Model empty() {
        JsonObject geometry = new JsonObject(), description = new JsonObject();
        description.addProperty("texture_width", 1); description.addProperty("texture_height", 1);
        geometry.add("description", description); geometry.add("bones", new JsonArray());
        return new Model(geometry, 0, false);
    }
    /** More than this is a mistake in a file, or someone trying to slow a server down. */
    public static final int MAX_QUADS = 6 * 400;

    /** Four corners of x, y, z, u, v, then the normal. */
    private static final int QUAD = 4 * 5 + 3;

    @FunctionalInterface
    public interface Sink {
        /** In blocks, ready for the game's vertex buffer. */
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz);
    }

    static final class Bone {
        final String name;
        /** The part it follows, or null when it follows its parent. */
        final Part part;
        final float px, py, pz;
        final float rx, ry, rz;
        final List<Bone> children = new ArrayList<>();
        final List<float[]> quads = new ArrayList<>();
        int index;
        /** The color channel tinting it, from the nearest {@code color_<n>} bone, or -1. */
        int channel = -1;

        Bone(String name, Part part, float[] pivot, float[] rotation) {
            this.name = name;
            this.part = part;
            this.px = pivot[0];
            this.py = 24 - pivot[1];
            this.pz = pivot[2];
            this.rx = rad(rotation[0]);
            this.ry = rad(rotation[1]);
            this.rz = rad(rotation[2]);
        }
    }

    private final Map<String, Bone> bones = new LinkedHashMap<>();
    private final float grow;
    private final boolean insideOut;
    private final boolean hidesHead;
    private final boolean translucent;
    private final List<Bone> top = new ArrayList<>();
    private int quadCount;

    public static Model parse(JsonObject file) {
        JsonArray geometries = file.getAsJsonArray("minecraft:geometry");
        return new Model(geometries.get(0).getAsJsonObject(), 0, false);
    }

    /**
     * Every cube grown by {@code width} pixels on each side and turned inside out,
     * with every face even where the texture leaves one out. Drawn in one color
     * with back faces culled, only the rim around the cosmetic shows: an outline
     * whose edges meet at the corners.
     */
    public static Model outline(JsonObject file, float width) {
        JsonArray geometries = file.getAsJsonArray("minecraft:geometry");
        return new Model(geometries.get(0).getAsJsonObject(), width, true);
    }

    private Model(JsonObject geometry, float grow, boolean insideOut) {
        this.grow = grow;
        this.insideOut = insideOut;
        JsonObject description = geometry.getAsJsonObject("description");
        JsonElement blending = description.get("spectra_translucent");
        if (blending != null && (!blending.isJsonPrimitive() || !blending.getAsJsonPrimitive().isBoolean())) throw new IllegalArgumentException("translucency must be a boolean");
        translucent = !insideOut && blending != null && blending.getAsBoolean();
        boolean hide = false;
        if (description.has("spectra_hidden_parts")) {
            JsonArray parts = description.getAsJsonArray("spectra_hidden_parts");
            if (parts.size() > 1 || parts.size() == 1 && !"head".equals(parts.get(0).getAsString())) throw new IllegalArgumentException("unsupported hidden player part");
            hide = parts.size() == 1;
        }
        hidesHead = hide;
        float tw = description.get("texture_width").getAsFloat();
        float th = description.get("texture_height").getAsFloat();

        Map<String, String> parents = new LinkedHashMap<>();
        for (JsonElement e : geometry.getAsJsonArray("bones")) {
            JsonObject o = e.getAsJsonObject();
            String name = o.get("name").getAsString();
            // Something to model around, not part of the cosmetic.
            if (name.startsWith("ref_")) continue;
            Bone bone = new Bone(name, Part.ofBone(name), vec(o, "pivot"), vec(o, "rotation"));
            bone.index = bones.size();
            if (bones.put(name, bone) != null) throw new IllegalArgumentException("two bones named " + name);
            if (o.has("parent")) parents.put(name, o.get("parent").getAsString());
            boolean mirror = o.has("mirror") && o.get("mirror").getAsBoolean();
            if (!o.has("cubes")) continue;
            for (JsonElement cube : o.getAsJsonArray("cubes")) addCube(bone, cube.getAsJsonObject(), mirror, tw, th);
        }
        for (Bone bone : bones.values()) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (String at = bone.name; at != null && seen.add(at) && bone.channel < 0; at = parents.get(at)) bone.channel = channelOf(at);
        }
        for (Bone bone : bones.values()) {
            Bone parent = bones.get(parents.get(bone.name));
            // A bone that follows a body part does so whatever it is nested in.
            if (bone.part != null || parent == null) top.add(bone);
            else parent.children.add(bone);
        }
        int reachable = 0;
        for (Bone bone : top) reachable += count(bone);
        if (reachable != bones.size()) throw new IllegalArgumentException("bones are their own ancestors");
    }

    private static int count(Bone bone) {
        int n = 1;
        for (Bone child : bone.children) n += count(child);
        return n;
    }

    int boneCount() {
        return bones.size();
    }

    Bone bone(String name) {
        return bones.get(name);
    }

    /** Where a pet rests: x and z of its first bone that follows no body part, or null. */
    public float[] spot() {
        for (Bone bone : top) if (bone.part == null) return new float[] {bone.px, bone.pz};
        return null;
    }

    /** Moves and turns every bone that follows no body part to where {@code at} says the pet stands. */
    void place(float[] anim, float[] at) {
        float[] spot = spot();
        if (spot == null) return;
        float c = (float) Math.cos(at[3]), s = (float) Math.sin(at[3]);
        for (Bone bone : top) {
            if (bone.part != null) continue;
            int i = bone.index * 9;
            float x = bone.px - spot[0] + anim[i], z = bone.pz - spot[1] + anim[i + 2];
            anim[i] = at[0] + c * x + s * z - bone.px;
            anim[i + 1] -= at[1];
            anim[i + 2] = at[2] - s * x + c * z - bone.pz;
            anim[i + 4] += at[3];
        }
    }

    public boolean hidesHead() { return hidesHead; }
    public boolean translucent() { return translucent; }

    public int quadCount() {
        return quadCount;
    }

    /** {@code color_0}, {@code color_1_wing} … name a tint channel; -1 for any other name. */
    public static int channelOf(String name) {
        java.util.regex.Matcher match = java.util.regex.Pattern.compile("^color_(\\d)(?:_|$)").matcher(name);
        return match.find() ? match.group(1).charAt(0) - '0' : -1;
    }

    /** Marks a texel used by an untinted face in {@link #channelMap}. */
    public static final int UNTINTED = -2;

    /**
     * Which channel each texel of a {@code width} x {@code height} texture belongs to:
     * -1 unused, {@link #UNTINTED}, or a channel number. Kept in step with Spectra-Web's
     * bedrock.ts channelMap.
     */
    public int[] channelMap(int width, int height) {
        int[] map = new int[width * height];
        java.util.Arrays.fill(map, -1);
        for (Bone bone : bones.values()) {
            int owner = bone.channel >= 0 ? bone.channel : UNTINTED;
            for (float[] q : bone.quads) {
                float minU = Float.MAX_VALUE, maxU = -Float.MAX_VALUE, minV = Float.MAX_VALUE, maxV = -Float.MAX_VALUE;
                for (int c = 0; c < 20; c += 5) {
                    minU = Math.min(minU, q[c + 3]); maxU = Math.max(maxU, q[c + 3]);
                    minV = Math.min(minV, q[c + 4]); maxV = Math.max(maxV, q[c + 4]);
                }
                int x0 = Math.max(0, (int) Math.floor(minU * width + 1e-4)), x1 = Math.min(width, (int) Math.ceil(maxU * width - 1e-4));
                int y0 = Math.max(0, (int) Math.floor(minV * height + 1e-4)), y1 = Math.min(height, (int) Math.ceil(maxV * height - 1e-4));
                for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                    int i = y * width + x;
                    if (map[i] == -1 || owner >= 0) map[i] = owner;
                }
            }
        }
        return map;
    }

    private void addCube(Bone bone, JsonObject o, boolean boneMirror, float tw, float th) {
        float[] origin = vec(o, "origin"), size = vec(o, "size");
        float inflate = (o.has("inflate") ? o.get("inflate").getAsFloat() : 0) + grow;
        boolean mirror = o.has("mirror") ? o.get("mirror").getAsBoolean() : boneMirror;

        float x0 = origin[0] - inflate, x1 = origin[0] + size[0] + inflate;
        float y0 = 24 - origin[1] - size[1] - inflate, y1 = 24 - origin[1] + inflate;
        float z0 = origin[2] - inflate, z1 = origin[2] + size[2] + inflate;
        if (mirror) {
            float swap = x0;
            x0 = x1;
            x1 = swap;
        }

        Mat4 turn = null;
        if (o.has("rotation")) {
            float[] r = vec(o, "rotation"), p = o.has("pivot") ? vec(o, "pivot") : new float[] {0, 0, 0};
            turn = new Mat4().identity().translate(p[0], 24 - p[1], p[2])
                    .rotateZYX(rad(r[0]), rad(r[1]), rad(r[2])).translate(-p[0], p[1] - 24, -p[2]);
        }

        float[] a = {x0, y0, z0}, b = {x1, y0, z0}, c = {x1, y1, z0}, d = {x0, y1, z0};
        float[] e = {x0, y0, z1}, f = {x1, y0, z1}, g = {x1, y1, z1}, h = {x0, y1, z1};

        float[] up, down, east, north, west, south;
        JsonElement uv = o.get("uv");
        if (uv != null && uv.isJsonObject()) {
            JsonObject faces = uv.getAsJsonObject();
            up = face(faces, "up");
            down = face(faces, "down");
            east = face(faces, "east");
            north = face(faces, "north");
            west = face(faces, "west");
            south = face(faces, "south");
        } else {
            float u = uv == null ? 0 : uv.getAsJsonArray().get(0).getAsFloat();
            float v = uv == null ? 0 : uv.getAsJsonArray().get(1).getAsFloat();
            float w = (float) Math.floor(size[0]), l = (float) Math.floor(size[1]), t = (float) Math.floor(size[2]);
            up = new float[] {u + t, v, u + t + w, v + t};
            down = new float[] {u + t + w, v + t, u + t + w + w, v};
            east = new float[] {u, v + t, u + t, v + t + l};
            north = new float[] {u + t, v + t, u + t + w, v + t + l};
            west = new float[] {u + t + w, v + t, u + t + w + t, v + t + l};
            south = new float[] {u + t + w + t, v + t, u + t + w + t + w, v + t + l};
        }
        // Bedrock's east is the side with the smaller x, as Blockbench shows it.
        quad(bone, turn, up, f, e, a, b, 0, -1, 0, mirror, tw, th);
        quad(bone, turn, down, c, d, h, g, 0, 1, 0, mirror, tw, th);
        quad(bone, turn, east, a, e, h, d, -1, 0, 0, mirror, tw, th);
        quad(bone, turn, north, b, a, d, c, 0, 0, -1, mirror, tw, th);
        quad(bone, turn, west, f, b, c, g, 1, 0, 0, mirror, tw, th);
        quad(bone, turn, south, e, f, g, h, 0, 0, 1, mirror, tw, th);
    }

    private void quad(Bone bone, Mat4 turn, float[] uv, float[] p0, float[] p1, float[] p2, float[] p3,
                      float nx, float ny, float nz, boolean mirror, float tw, float th) {
        // A hull must stay closed, so it keeps the faces the texture leaves out.
        if (uv == null && !insideOut) return;
        if (uv == null) uv = new float[4];
        if (++quadCount > MAX_QUADS) throw new IllegalArgumentException("more than " + MAX_QUADS + " faces");
        float u0 = uv[0] / tw, v0 = uv[1] / th, u1 = uv[2] / tw, v1 = uv[3] / th;
        float[] q = new float[QUAD];
        float[][] uvs = {{u1, v0}, {u0, v0}, {u0, v1}, {u1, v1}};
        float[][] points = {p0, p1, p2, p3};
        int turns = uv.length > 4 ? (int) uv[4] : 0;
        // Mirroring swaps x0 and x1, which turns a face inside out; walking the corners backwards turns it back.
        boolean reverse = mirror != insideOut;
        for (int i = 0; i < 4; i++) {
            int k = reverse ? 3 - i : i;
            corner(q, i, turn, points[k], uvs[(k + turns) % 4]);
        }
        if (mirror) nx = -nx;
        // The inner side is what shows, so it is lit as the side facing the viewer.
        if (insideOut) { nx = -nx; ny = -ny; nz = -nz; }
        if (turn != null) {
            float x = turn.x(nx, ny, nz) - turn.m[3], y = turn.y(nx, ny, nz) - turn.m[7], z = turn.z(nx, ny, nz) - turn.m[11];
            nx = x;
            ny = y;
            nz = z;
        }
        q[20] = nx;
        q[21] = ny;
        q[22] = nz;
        bone.quads.add(q);
    }

    private static void corner(float[] q, int i, Mat4 turn, float[] p, float[] uv) {
        i *= 5;
        q[i] = turn == null ? p[0] : turn.x(p[0], p[1], p[2]);
        q[i + 1] = turn == null ? p[1] : turn.y(p[0], p[1], p[2]);
        q[i + 2] = turn == null ? p[2] : turn.z(p[0], p[1], p[2]);
        q[i + 3] = uv[0];
        q[i + 4] = uv[1];
    }

    private static float[] face(JsonObject faces, String name) {
        if (!faces.has(name)) return null;
        JsonObject o = faces.getAsJsonObject(name);
        JsonArray uv = o.getAsJsonArray("uv"), size = o.getAsJsonArray("uv_size");
        float u = uv.get(0).getAsFloat(), v = uv.get(1).getAsFloat();
        int turns = o.has("uv_rotation") ? o.get("uv_rotation").getAsInt() / 90 & 3 : 0;
        return new float[] {u, v, u + size.get(0).getAsFloat(), v + size.get(1).getAsFloat(), turns};
    }

    private static float[] vec(JsonObject o, String key) {
        if (!o.has(key)) return new float[3];
        JsonArray a = o.getAsJsonArray(key);
        return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    /** @param bones nine numbers per bone, from {@link Animator#bones()} */
    public void draw(Pose pose, float[] bones, Sink sink) {
        for (Bone bone : top) draw(bone, pose, bones, new Mat4().identity(), sink);
    }

    private void draw(Bone bone, Pose pose, float[] anim, Mat4 parent, Sink sink) {
        int i = bone.index * 9;
        Mat4 m = new Mat4().set(parent);
        float sx = anim[i + 6], sy = anim[i + 7], sz = anim[i + 8];
        if (sx == 0 && sy == 0 && sz == 0) return;
        if (bone.part != null) {
            Part p = bone.part;
            m.translate(pose.get(p, 0) + anim[i], pose.get(p, 1) - anim[i + 1], pose.get(p, 2) + anim[i + 2])
                    .rotateZYX(pose.get(p, 3) + anim[i + 3], pose.get(p, 4) + anim[i + 4], pose.get(p, 5) + anim[i + 5])
                    .scale(sx, sy, sz)
                    .translate(-p.x, -p.y, -p.z);
        } else {
            m.translate(bone.px + anim[i], bone.py - anim[i + 1], bone.pz + anim[i + 2])
                    .rotateZYX(bone.rx + anim[i + 3], bone.ry + anim[i + 4], bone.rz + anim[i + 5])
                    .scale(sx, sy, sz)
                    .translate(-bone.px, -bone.py, -bone.pz);
        }
        for (float[] q : bone.quads) {
            float nx = m.m[0] * q[20] + m.m[1] * q[21] + m.m[2] * q[22];
            float ny = m.m[4] * q[20] + m.m[5] * q[21] + m.m[6] * q[22];
            float nz = m.m[8] * q[20] + m.m[9] * q[21] + m.m[10] * q[22];
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l > 0) {
                nx /= l;
                ny /= l;
                nz /= l;
            }
            for (int c = 0; c < 20; c += 5) {
                float x = q[c], y = q[c + 1], z = q[c + 2];
                sink.vertex(m.x(x, y, z) / 16, m.y(x, y, z) / 16, m.z(x, y, z) / 16, q[c + 3], q[c + 4], nx, ny, nz);
            }
        }
        for (Bone child : bone.children) draw(child, pose, anim, m, sink);
    }
}
