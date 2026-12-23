package app.spectra.cosmetics.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** A deliberately bounded subset of Bedrock/Snowstorm local-space emitters. Java 8. */
public final class Particles {
    public static final int MAX_PARTICLES = 128;
    private static final Set<String> COMPONENTS = new HashSet<>(Arrays.asList(
        "emitter_local_space", "emitter_lifetime_looping", "emitter_lifetime_once",
        "emitter_rate_steady", "emitter_rate_instant", "emitter_shape_point", "emitter_shape_sphere",
        "emitter_shape_box", "emitter_shape_disc", "particle_lifetime_expression", "particle_initial_speed",
        "particle_initial_spin", "particle_motion_dynamic", "particle_appearance_billboard", "particle_appearance_tinting"));

    public static final class Definition {
        final Molang.Expr active, sleep, rate, maximum, lifetime, speed, rotation, spin, drag, radius;
        final Molang.Expr[] offset, direction, dimensions, acceleration, size, color;
        final boolean looping, instant, surface, outward, local;
        final String shape;
        final int textureWidth, textureHeight;
        final float[] uv, uvSize, uvStep;
        final int frames;
        final float fps;
        final boolean stretch, loopFrames;

        private Definition(JsonObject file) {
            if (!"1.10.0".equals(string(file, "format_version", "1.10.0"))) throw bad("Use particle format_version 1.10.0");
            JsonObject effect = required(file, "particle_effect");
            for (String key : Arrays.asList("curves", "events")) {
                if (effect.has(key) && !effect.getAsJsonObject(key).entrySet().isEmpty()) throw bad(key + " are not supported yet");
            }
            JsonObject render = required(required(effect, "description"), "basic_render_parameters");
            String material = string(render, "material", "particles_blend");
            if (!material.equals("particles_blend") && !material.equals("particles_alpha")) throw bad("Use material particles_blend or particles_alpha");
            JsonObject raw = required(effect, "components"), c = new JsonObject();
            for (Map.Entry<String, JsonElement> e : raw.entrySet()) {
                if (!e.getKey().startsWith("minecraft:") || !COMPONENTS.contains(e.getKey().substring(10))) throw bad("Unsupported particle component: " + e.getKey());
                c.add(e.getKey().substring(10), e.getValue());
            }
            JsonObject local = object(c, "emitter_local_space");
            this.local = bool(local, "position", false);
            if (this.local != bool(local, "rotation", false) || bool(local, "velocity", false))
                throw bad("Use emitter_local_space position/rotation both true for an aura or both false for a world trail; velocity=false");
            exclusive(c, "emitter_lifetime_looping", "emitter_lifetime_once");
            looping = c.has("emitter_lifetime_looping");
            JsonObject timing = object(c, looping ? "emitter_lifetime_looping" : "emitter_lifetime_once");
            active = expr(timing, "active_time", 1); sleep = expr(timing, "sleep_time", 0);
            exclusive(c, "emitter_rate_steady", "emitter_rate_instant");
            instant = c.has("emitter_rate_instant");
            JsonObject emission = object(c, instant ? "emitter_rate_instant" : "emitter_rate_steady");
            rate = expr(emission, instant ? "num_particles" : "spawn_rate", 1);
            maximum = expr(emission, "max_particles", 64);
            String selected = "point";
            int shapes = 0;
            for (String s : Arrays.asList("point", "sphere", "box", "disc")) if (c.has("emitter_shape_" + s)) { selected = s; shapes++; }
            if (shapes > 1) throw bad("Choose a single emitter shape");
            shape = selected;
            JsonObject geometry = object(c, "emitter_shape_" + shape);
            radius = expr(geometry, "radius", 0.5f); offset = vector(geometry, "offset", 3, 0);
            dimensions = vector(geometry, "half_dimensions", 3, 0.5f);
            surface = bool(geometry, "surface_only", false);
            if (surface && shape.equals("box")) throw bad("Box surface_only is not supported yet");
            if (shape.equals("disc") && geometry.has("plane_normal")) {
                JsonElement normal = geometry.get("plane_normal");
                if (!(normal.isJsonPrimitive() && normal.getAsString().equals("y")) && !normal.toString().equals("[0,1,0]")) throw bad("Use disc plane_normal y");
            }
            JsonElement dir = geometry.get("direction");
            if (dir != null && dir.isJsonPrimitive() && !dir.getAsString().equals("outwards") && !dir.getAsString().equals("inwards")) throw bad("Unknown emitter direction");
            direction = dir != null && dir.isJsonArray() ? expressions(dir.getAsJsonArray(), 3) : null;
            outward = dir == null || !dir.isJsonPrimitive() || !dir.getAsString().equals("inwards");
            JsonObject life = object(c, "particle_lifetime_expression");
            if (life.has("expiration_expression")) throw bad("expiration_expression is not supported yet");
            lifetime = expr(life, "max_lifetime", 1);
            speed = c.has("particle_initial_speed") ? expression(c.get("particle_initial_speed")) : Molang.constant(0);
            JsonObject spinConfig = object(c, "particle_initial_spin");
            rotation = expr(spinConfig, "rotation", 0); spin = expr(spinConfig, "rotation_rate", 0);
            JsonObject motion = object(c, "particle_motion_dynamic");
            acceleration = vector(motion, "linear_acceleration", 3, 0); drag = expr(motion, "linear_drag_coefficient", 0);
            if (motion.has("rotation_acceleration") || motion.has("rotation_drag_coefficient")) throw bad("Rotational acceleration/drag are not supported yet");
            JsonObject billboard = required(c, "particle_appearance_billboard");
            String mode = string(billboard, "facing_camera_mode", "rotate_xyz");
            if (!mode.equals("rotate_xyz")) throw bad("Use facing_camera_mode rotate_xyz");
            size = vector(billboard, "size", 2, 0.05f);
            JsonObject texture = object(billboard, "uv");
            textureWidth = integer(texture, "texture_width", 16, 1, 256); textureHeight = integer(texture, "texture_height", 16, 1, 256);
            JsonObject flipbook = object(texture, "flipbook");
            boolean flip = texture.has("flipbook");
            uv = numbers(flip ? flipbook : texture, flip ? "base_UV" : "uv", new float[] {0, 0});
            uvSize = numbers(flip ? flipbook : texture, flip ? "size_UV" : "uv_size", new float[] {textureWidth, textureHeight});
            uvStep = numbers(flipbook, "step_UV", new float[] {0, 0});
            frames = integer(flipbook, "max_frame", 1, 1, 128);
            fps = bounded(number(flipbook, "frames_per_second", 8), 0, 120);
            stretch = bool(flipbook, "stretch_to_lifetime", false); loopFrames = bool(flipbook, "loop", false);
            color = vector(object(c, "particle_appearance_tinting"), "color", 4, 1);
        }

        public Emitter emitter(long seed) { return new Emitter(this, seed); }
    }

    public static Definition parse(JsonObject file) { return new Definition(file); }

    public static final class Emitter {
        private final Definition d;
        private final Random random;
        private final Molang.Context context = new Molang.Context();
        private final List<Particle> particles = new ArrayList<>();
        private float clock, duration, rest, credit;
        private boolean emitted, finished;
        private double[] origin = new double[4];

        private Emitter(Definition d, long seed) { this.d = d; random = new Random(seed); context.random = random; start(); }
        private void start() {
            for (int i = 0; i < 4; i++) context.emitterRandom[i] = random.nextFloat();
            context.emitterAge = 0; clock = 0; emitted = false;
            duration = value(d.active, context, 0.05f, 300); rest = value(d.sleep, context, 0, 300);
            context.emitterLifetime = duration;
        }

        /** Called once per game tick, independent of frame rate. Hidden wearers leave no particles. */
        public void tick(boolean visible) {
            tick(visible, new double[4]);
        }
        public void tick(boolean visible, double[] transform) {
            double dx = transform[0] - origin[0], dy = transform[1] - origin[1], dz = transform[2] - origin[2];
            if (dx * dx + dy * dy + dz * dz > 32 * 32) particles.clear();
            origin = transform.clone();
            if (!visible) { particles.clear(); credit = 0; return; }
            for (Iterator<Particle> it = particles.iterator(); it.hasNext();) {
                Particle p = it.next();
                p.age += 0.05f;
                if (p.age >= p.lifetime) { it.remove(); continue; }
                p.context.particleAge = p.age; p.context.emitterAge = clock;
                p.oldX = p.x; p.oldY = p.y; p.oldZ = p.z;
                float drag = value(d.drag, p.context, 0, 100);
                p.vx = (p.vx + evaluate(d.acceleration[0], p.context) * 0.05f) / (1 + drag * 0.05f);
                p.vy = (p.vy + evaluate(d.acceleration[1], p.context) * 0.05f) / (1 + drag * 0.05f);
                p.vz = (p.vz + evaluate(d.acceleration[2], p.context) * 0.05f) / (1 + drag * 0.05f);
                p.x += p.vx * 0.05f; p.y += p.vy * 0.05f; p.z += p.vz * 0.05f;
                if (Math.abs(p.x) > 8 || Math.abs(p.y) > 8 || Math.abs(p.z) > 8) it.remove();
            }
            context.emitterAge = clock;
            if (!finished && clock < duration) {
                int cap = (int) value(d.maximum, context, 0, MAX_PARTICLES);
                if (d.instant) {
                    if (!emitted) credit += value(d.rate, context, 0, MAX_PARTICLES);
                    emitted = true;
                } else credit = Math.min(MAX_PARTICLES, credit + value(d.rate, context, 0, 64) * 0.05f);
                while (credit >= 1 && particles.size() < cap) { particles.add(spawn()); credit--; }
                if (particles.size() >= cap) credit = 0;
            }
            clock += 0.05f;
            if (!finished && clock >= duration + rest) { if (d.looping) start(); else finished = true; }
        }

        private Particle spawn() {
            Particle p = new Particle();
            p.context.random = random;
            System.arraycopy(context.emitterRandom, 0, p.context.emitterRandom, 0, 4);
            p.context.emitterAge = clock; p.context.emitterLifetime = duration;
            for (int i = 0; i < 4; i++) p.context.particleRandom[i] = random.nextFloat();
            p.lifetime = value(d.lifetime, p.context, 0.05f, 10); p.context.particleLifetime = p.lifetime;
            float x = 0, y = 0, z = 0;
            if (d.shape.equals("sphere")) {
                y = random.nextFloat() * 2 - 1;
                double angle = random.nextDouble() * Math.PI * 2;
                float r = value(d.radius, p.context, 0, 4) * (d.surface ? 1 : (float) Math.cbrt(random.nextDouble()));
                float horizontal = (float) Math.sqrt(1 - y * y);
                x = (float) Math.cos(angle) * horizontal * r; z = (float) Math.sin(angle) * horizontal * r; y *= r;
            } else if (d.shape.equals("disc")) {
                double angle = random.nextDouble() * Math.PI * 2;
                float r = value(d.radius, p.context, 0, 4) * (d.surface ? 1 : (float) Math.sqrt(random.nextDouble()));
                x = (float) Math.cos(angle) * r; z = (float) Math.sin(angle) * r;
            } else if (d.shape.equals("box")) {
                x = (random.nextFloat() * 2 - 1) * value(d.dimensions[0], p.context, 0, 4);
                y = (random.nextFloat() * 2 - 1) * value(d.dimensions[1], p.context, 0, 4);
                z = (random.nextFloat() * 2 - 1) * value(d.dimensions[2], p.context, 0, 4);
            }
            float dx = x, dy = y, dz = z;
            if (d.direction != null) { dx = evaluate(d.direction[0], p.context); dy = evaluate(d.direction[1], p.context); dz = evaluate(d.direction[2], p.context); }
            else if (!d.outward) { dx = -dx; dy = -dy; dz = -dz; }
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), speed = value(d.speed, p.context, -8, 8);
            if (length > 0) { p.vx = dx / length * speed; p.vy = dy / length * speed; p.vz = dz / length * speed; }
            p.x = x + value(d.offset[0], p.context, -4, 4); p.y = y + value(d.offset[1], p.context, -4, 4); p.z = z + value(d.offset[2], p.context, -4, 4);
            p.oldX = p.x; p.oldY = p.y; p.oldZ = p.z;
            if (!d.local) {
                double yaw = Math.toRadians(origin[3]); float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
                float px = p.x, pz = p.z, vx = p.vx, vz = p.vz;
                p.x = c * px + s * pz; p.z = s * px - c * pz;
                p.vx = c * vx + s * vz; p.vz = s * vx - c * vz;
                p.oldX = p.x; p.oldZ = p.z;
                p.anchorX = origin[0]; p.anchorY = origin[1]; p.anchorZ = origin[2];
            }
            p.rotation = evaluate(d.rotation, p.context); p.spin = value(d.spin, p.context, -3600, 3600);
            return p;
        }

        public int count() { return particles.size(); }

        /** Owns copied positions, UVs and colors; safe to retain in a deferred render command. */
        public Frame frame(float partialTick, float[] basis) {
            return frame(partialTick, basis, new double[4]);
        }
        public Frame frame(float partialTick, float[] basis, double[] transform) {
            float partial = bounded(partialTick, 0, 1);
            float[] data = new float[particles.size() * 10]; int[] colors = new int[particles.size()];
            for (int i = 0; i < particles.size(); i++) {
                Particle p = particles.get(i); Molang.Context c = p.context;
                float age = Math.max(0, p.age - 0.05f + partial * 0.05f);
                c.particleAge = age; c.emitterAge = clock;
                int base = i * 10;
                data[base] = p.oldX + (p.x - p.oldX) * partial;
                data[base + 1] = 1.5f - (p.oldY + (p.y - p.oldY) * partial);
                data[base + 2] = p.oldZ + (p.z - p.oldZ) * partial;
                if (!d.local) {
                    double dx = p.anchorX + data[base] - transform[0];
                    double dy = p.anchorY + (1.5 - data[base + 1]) - transform[1];
                    double dz = p.anchorZ + data[base + 2] - transform[2];
                    double yaw = Math.toRadians(transform[3]), cosine = Math.cos(yaw), sine = Math.sin(yaw);
                    data[base] = (float) (cosine * dx + sine * dz);
                    data[base + 1] = (float) (1.5 - dy);
                    data[base + 2] = (float) (sine * dx - cosine * dz);
                }
                data[base + 3] = value(d.size[0], c, 0, 0.5f); data[base + 4] = value(d.size[1], c, 0, 0.5f);
                data[base + 5] = (float) Math.toRadians(p.rotation + p.spin * age);
                int frame = d.stretch ? (int) (age / p.lifetime * d.frames) : (int) (age * d.fps);
                frame = d.loopFrames ? frame % d.frames : Math.min(frame, d.frames - 1);
                float u = d.uv[0] + d.uvStep[0] * frame, v = d.uv[1] + d.uvStep[1] * frame;
                data[base + 6] = u / d.textureWidth; data[base + 7] = v / d.textureHeight;
                data[base + 8] = (u + d.uvSize[0]) / d.textureWidth; data[base + 9] = (v + d.uvSize[1]) / d.textureHeight;
                colors[i] = ((int) (value(d.color[3], c, 0, 1) * 255) << 24) | ((int) (value(d.color[0], c, 0, 1) * 255) << 16)
                    | ((int) (value(d.color[1], c, 0, 1) * 255) << 8) | (int) (value(d.color[2], c, 0, 1) * 255);
            }
            return new Frame(data, colors, basis.clone());
        }
    }

    private static final class Particle {
        final Molang.Context context = new Molang.Context();
        float x, y, z, oldX, oldY, oldZ, vx, vy, vz, age, lifetime, rotation, spin;
        double anchorX, anchorY, anchorZ;
    }

    @FunctionalInterface public interface Sink { void vertex(float x, float y, float z, float u, float v, int argb); }

    public static final class Frame {
        public static final Frame EMPTY = new Frame(new float[0], new int[0], new float[6]);
        private final float[] data, basis;
        private final int[] colors;
        private Frame(float[] data, int[] colors, float[] basis) { this.data = data; this.colors = colors; this.basis = basis; }
        public int count() { return colors.length; }
        /** The same particles in a chosen color; each keeps its own alpha and shading. */
        public Frame recolored(Look.Shift shift) {
            if (shift == null || colors.length == 0) return this;
            int[] moved = new int[colors.length];
            for (int i = 0; i < colors.length; i++) moved[i] = shift.apply(colors[i]);
            return new Frame(data, moved, basis);
        }
        public void draw(Sink sink) {
            for (int i = 0; i < colors.length; i++) {
                int at = i * 10;
                float s = (float) Math.sin(data[at + 5]), c = (float) Math.cos(data[at + 5]);
                for (int corner = 0; corner < 4; corner++) {
                    float x = (corner == 0 || corner == 3 ? -1 : 1) * data[at + 3];
                    float y = (corner < 2 ? 1 : -1) * data[at + 4];
                    float right = x * c - y * s, up = x * s + y * c;
                    sink.vertex(data[at] + basis[0] * right + basis[3] * up,
                        data[at + 1] + basis[1] * right + basis[4] * up,
                        data[at + 2] + basis[2] * right + basis[5] * up,
                        corner == 0 || corner == 3 ? data[at + 6] : data[at + 8],
                        corner < 2 ? data[at + 7] : data[at + 9], colors[i]);
                }
            }
        }
    }

    public static float[] billboard(float bodyYaw, float cameraYaw, float cameraPitch) {
        double yaw = Math.toRadians(bodyYaw - cameraYaw), pitch = Math.toRadians(cameraPitch);
        float s = (float) Math.sin(yaw), c = (float) Math.cos(yaw), sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch);
        return new float[] {c, 0, s, -s * sp, -cp, c * sp};
    }
    public static float yaw(float before, float current, float partial) {
        float delta = (current - before) % 360; if (delta < -180) delta += 360; if (delta >= 180) delta -= 360;
        return before + bounded(partial, 0, 1) * delta;
    }
    private static IllegalArgumentException bad(String reason) { return new IllegalArgumentException(reason); }
    private static JsonObject object(JsonObject o, String key) { return o.has(key) ? o.getAsJsonObject(key) : new JsonObject(); }
    private static JsonObject required(JsonObject o, String key) { if (!o.has(key)) throw bad("Missing " + key); return o.getAsJsonObject(key); }
    private static String string(JsonObject o, String key, String fallback) { return o.has(key) ? o.get(key).getAsString() : fallback; }
    private static boolean bool(JsonObject o, String key, boolean fallback) { return o.has(key) ? o.get(key).getAsBoolean() : fallback; }
    private static float number(JsonObject o, String key, float fallback) { return o.has(key) ? o.get(key).getAsFloat() : fallback; }
    private static int integer(JsonObject o, String key, int fallback, int min, int max) {
        float n = number(o, key, fallback); if (!Float.isFinite(n) || n < min || n > max || n != (int) n) throw bad("Invalid " + key);
        return (int) n;
    }
    private static Molang.Expr expr(JsonObject o, String key, float fallback) { return o.has(key) ? expression(o.get(key)) : Molang.constant(fallback); }
    private static Molang.Expr expression(JsonElement e) {
        if (!e.isJsonPrimitive()) throw bad("Particle fields need a number or a Molang expression");
        if (e.getAsJsonPrimitive().isNumber()) { float value = e.getAsFloat(); if (!Float.isFinite(value)) throw bad("Non-finite particle value"); return Molang.constant(value); }
        return Molang.compile(e.getAsString());
    }
    private static Molang.Expr[] vector(JsonObject o, String key, int count, float fallback) {
        if (o.has(key)) return expressions(o.getAsJsonArray(key), count);
        Molang.Expr[] values = new Molang.Expr[count]; Arrays.fill(values, Molang.constant(fallback)); return values;
    }
    private static Molang.Expr[] expressions(JsonArray a, int count) {
        if (a.size() != count) throw bad("Expected " + count + " particle vector values");
        Molang.Expr[] values = new Molang.Expr[count]; for (int i = 0; i < count; i++) values[i] = expression(a.get(i)); return values;
    }
    private static float[] numbers(JsonObject o, String key, float[] fallback) {
        if (!o.has(key)) return fallback;
        JsonArray a = o.getAsJsonArray(key); if (a.size() != fallback.length) throw bad("Invalid " + key);
        float[] result = new float[a.size()]; for (int i = 0; i < result.length; i++) { result[i] = a.get(i).getAsFloat(); if (!Float.isFinite(result[i])) throw bad("Invalid " + key); } return result;
    }
    private static void exclusive(JsonObject o, String a, String b) { if (o.has(a) && o.has(b)) throw bad("Choose " + a + " or " + b); }
    private static float evaluate(Molang.Expr expression, Molang.Context c) { float value = expression.eval(c); return Float.isFinite(value) ? value : 0; }
    private static float value(Molang.Expr expression, Molang.Context c, float min, float max) { return bounded(evaluate(expression, c), min, max); }
    private static float bounded(float value, float min, float max) { return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : min; }
}
