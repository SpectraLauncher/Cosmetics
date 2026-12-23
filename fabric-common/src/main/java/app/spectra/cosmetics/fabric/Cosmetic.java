package app.spectra.cosmetics.fabric;

import app.spectra.cosmetics.core.Animation;
import app.spectra.cosmetics.core.Look;
import app.spectra.cosmetics.core.Model;
import app.spectra.cosmetics.core.ModelStore;
import app.spectra.cosmetics.core.Particles;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * One loaded cosmetic: a model (geometry.json or *.geo.json), a texture
 * (texture.png or the only .png), and optionally animations (animations.json or
 * *.animation.json), triggers.json and emissive.png. The second names are what
 * Blockbench gives its exports. A {@link Look} from the website wardrobe makes a
 * copy with its own textures, geometry and outline. A cosmetic published on the
 * website comes from its bundle instead, read only as JSON and PNG.
 */
public final class Cosmetic {
        private final String id;
        private final Model model;
        private final Animation.Set animations;
        private final Platform.Texture texture;
        private final Platform.Texture emissive;
        private final Particles.Definition particles;
        private final Platform.Texture particleTexture;
        private final Look look;
        private final Model outline;
        private final Platform.Texture outlineTexture;
        /** Worn in the pet slot: it walks after its owner instead of hanging on them. */
        boolean pet;
        /** Worn as the player's own cape, which the game draws. */
        boolean cape;
        public Cosmetic(String id, Model model, Animation.Set animations, Platform.Texture texture, Platform.Texture emissive,
                        Particles.Definition particles, Platform.Texture particleTexture) {
            this(id, model, animations, texture, emissive, particles, particleTexture, Look.PLAIN, null, null);
        }
        private Cosmetic(String id, Model model, Animation.Set animations, Platform.Texture texture, Platform.Texture emissive,
                        Particles.Definition particles, Platform.Texture particleTexture, Look look, Model outline, Platform.Texture outlineTexture) {
            this.id = id;
            this.model = model;
            this.animations = animations;
            this.texture = texture;
            this.emissive = emissive;
            this.particles = particles; this.particleTexture = particleTexture;
            this.look = look; this.outline = outline; this.outlineTexture = outlineTexture;
        }
        public String id() { return id; }
        public Model model() { return model; }
        public Animation.Set animations() { return animations; }
        public Platform.Texture texture() { return texture; }
        public Platform.Texture emissive() { return emissive; }
        public Particles.Definition particles() { return particles; }
        public Platform.Texture particleTexture() { return particleTexture; }
        public Look look() { return look; }
        /** The inside-out hull to draw in {@link #outlineTexture()} with back faces culled, or null. */
        public @Nullable Model outline() { return outline; }
        public @Nullable Platform.Texture outlineTexture() { return outlineTexture; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Cosmetic)) return false;
            Cosmetic other = (Cosmetic) value;
            return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(model, other.model) && java.util.Objects.equals(animations, other.animations) && java.util.Objects.equals(texture, other.texture) && java.util.Objects.equals(emissive, other.emissive) && look.equals(other.look);
        }
        @Override public int hashCode() { return java.util.Objects.hash(id, model, animations, texture, emissive, look); }

    /** The website takes model textures of up to 512 pixels a side and cape textures of up to 2048. */
    private static final int MAX_TEXTURE = 512, MAX_CAPE_TEXTURE = 2048;

    /** A folder in the config folder wins over a bundled cosmetic, so one can be edited while the game runs. */
    static Cosmetic load(String id, Path folder) throws IOException {
        return load(id, folder, id, Look.PLAIN);
    }

    static Cosmetic load(String id, Path folder, Look look) throws IOException {
        return load(id, folder, id, look);
    }

    static Cosmetic bundled(String id) throws IOException { return bundled(id, Look.PLAIN); }

    static Cosmetic bundled(String id, Look look) throws IOException { return load(id, null, "shared_" + id, look); }

    private static Cosmetic load(String id, Path folder, String textureKey, Look look) throws IOException {
        return load(id, folder, textureKey, look, null, MAX_TEXTURE);
    }

    /**
     * A cosmetic published on the website, from its bundle. A cape takes the design the
     * look chose from the bundle, or the player's own upload when given one.
     */
    static Cosmetic published(String id, String textureKey, ModelStore.Bundle bundle, Look look, @Nullable byte[] upload) throws IOException {
        java.util.Map<String, byte[]> files = new java.util.HashMap<>(bundle.files());
        int max = MAX_TEXTURE;
        if ("cloak".equals(bundle.slot)) {
            byte[] picture = upload != null ? upload : bundle.capeTexture(look.cape());
            // The game draws it as the player's own cape: it sways, and turns into the elytra.
            if (picture != null) picture = ModelStore.vanillaCape(picture);
            String geometry = picture == null ? null : ModelStore.capeGeometry(ModelStore.pngSize(picture)[0], ModelStore.pngSize(picture)[1]);
            if (geometry == null) throw new IOException(id + " has no cape texture in a cape layout");
            files.put("geometry.json", geometry.getBytes(StandardCharsets.UTF_8));
            files.put("texture.png", picture);
            files.remove("emissive.png"); files.remove("cape.json"); files.remove("animations.json");
            max = MAX_CAPE_TEXTURE;
        }
        Cosmetic cosmetic = load(id, null, textureKey, look, files, max);
        cosmetic.pet = "pet".equals(bundle.slot);
        cosmetic.cape = "cloak".equals(bundle.slot);
        return cosmetic;
    }

    private static Cosmetic load(String id, Path folder, String textureKey, Look look, java.util.Map<String, byte[]> files, int maxTexture) throws IOException {
        if (!app.spectra.cosmetics.core.WardrobeClient.ID.matcher(id).matches()) throw new IOException("bad id " + id);
        // Website ids have capitals; texture names may not.
        textureKey = textureKey.toLowerCase(java.util.Locale.ROOT);
        // Each look gets its own textures; equal looks share them through the callers' caches.
        if (!look.isPlain()) textureKey = textureKey + "_" + Integer.toHexString(look.key().hashCode());
        JsonElement geometry = json(id, folder, files, "geometry.json", ".geo.json");
        JsonElement particles = json(id, folder, files, "particle.json", ".particle.json");
        if (geometry == null && particles == null) throw new IOException("no model or particle effect for " + id);
        JsonElement animations = json(id, folder, files, "animations.json", ".animation.json");
        JsonElement triggers = json(id, folder, files, "triggers.json", null);
        JsonObject shape = geometry == null ? null : look.geometry(geometry.getAsJsonObject());
        Model model = shape == null ? Model.empty() : Model.parse(shape);
        Model outline = shape != null && look.hasOutline() ? Model.outline(shape, Look.OUTLINE_WIDTH) : null;
        Animation.Set animationSet = animations == null ? Animation.Set.EMPTY : Animation.parse(animations.getAsJsonObject(), triggers == null ? null : triggers.getAsJsonArray());
        Particles.Definition effect = particles == null ? null : Particles.parse(particles.getAsJsonObject());
        Platform.Texture sprite = effect == null ? null : texture(id, folder, files, "particle.png", null, true, textureKey);
        Platform.Texture base = null, glow = null, ink = null;
        try {
            if (geometry != null) {
                byte[] picture = bytes(id, folder, files, "texture.png", ".png");
                if (picture == null) throw new IOException(id + " has no texture.png");
                byte[] light = bytes(id, folder, files, "emissive.png", null);
                // color_<n> channels: white texels take the channel's color, chosen or from channels.json.
                int[] tints = look.tints(Look.channelDefaults(json(id, folder, files, "channels.json", null)));
                base = upload(textureKey, "texture.png", tint(recolor(look, picture, light, true), model, tints), maxTexture);
                if (light != null && look.glow()) glow = upload(textureKey, "emissive.png", tint(recolor(look, light, null, false), model, tints), maxTexture);
                if (outline != null) ink = upload(textureKey, "outline.png", look.outlineTexture(), maxTexture);
            } else base = sprite;
            return new Cosmetic(id, model, animationSet, base, glow, effect, sprite, look, outline, ink);
        } catch (IOException | RuntimeException failure) {
            if (base != null && base != sprite) Platform.release(base);
            if (glow != null) Platform.release(glow);
            if (ink != null) Platform.release(ink);
            if (sprite != null) Platform.release(sprite);
            throw failure;
        }
    }

    /** A texture this game cannot recolor (an unusual PNG layout) is drawn as authored rather than failing. */
    private static byte[] recolor(Look look, byte[] picture, @Nullable byte[] mask, boolean base) {
        try { return base ? look.texture(picture, mask) : look.emissive(picture); }
        catch (IOException | RuntimeException error) { return picture; }
    }

    private static byte[] tint(byte[] png, Model model, int[] tints) {
        try { return Look.tint(png, model, tints); }
        catch (IOException | RuntimeException error) { return png; }
    }

    private static Platform.Texture upload(String textureKey, String file, byte[] png, int maxTexture) throws IOException {
        return Platform.loadTexture(textureKey, file, new ByteArrayInputStream(png), maxTexture);
    }

    private static @Nullable InputStream open(String id, Path folder, java.util.Map<String, byte[]> files, String file, @Nullable String ending) throws IOException {
        if (files != null) {
            byte[] content = files.get(file);
            return content == null ? null : new ByteArrayInputStream(content);
        }
        if (folder != null && Files.isDirectory(folder)) {
            if (Files.exists(folder.resolve(file))) return Files.newInputStream(folder.resolve(file));
            if (ending == null) return null;
            try (Stream<Path> listed = Files.list(folder)) {
                Path found = listed.filter(p -> p.toString().endsWith(ending) && !p.endsWith("emissive.png") && !p.endsWith("particle.png")).sorted().findFirst().orElse(null);
                return found == null ? null : Files.newInputStream(found);
            }
        }
        return Cosmetic.class.getResourceAsStream("/cosmetics/" + id + "/" + file);
    }

    private static @Nullable byte[] bytes(String id, Path folder, java.util.Map<String, byte[]> files, String file, @Nullable String ending) throws IOException {
        try (InputStream in = open(id, folder, files, file, ending)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count; (count = in.read(buffer)) != -1; ) {
                if (out.size() + count > 4 << 20) throw new IOException(id + "/" + file + " is too large");
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        }
    }

    private static @Nullable JsonElement json(String id, Path folder, java.util.Map<String, byte[]> files, String file, @Nullable String ending) throws IOException {
        try (InputStream in = open(id, folder, files, file, ending)) {
            return in == null ? null : new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static @Nullable Platform.Texture texture(String id, Path folder, java.util.Map<String, byte[]> files, String file, @Nullable String ending, boolean required, String textureKey) throws IOException {
        try (InputStream in = open(id, folder, files, file, ending)) {
            if (in == null) {
                if (required) throw new IOException(id + " has no " + file);
                return null;
            }
            return Platform.loadTexture(textureKey, file, in, MAX_TEXTURE);
        }
    }

    void release() {
        Platform.release(texture);
        if (emissive != null) Platform.release(emissive);
        if (outlineTexture != null) Platform.release(outlineTexture);
        if (particleTexture != null && particleTexture != texture) Platform.release(particleTexture);
    }
}
