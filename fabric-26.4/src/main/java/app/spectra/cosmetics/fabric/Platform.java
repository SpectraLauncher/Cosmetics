package app.spectra.cosmetics.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import java.io.IOException;
import java.io.InputStream;

/** The small texture/entity API boundary for Minecraft 26.2. */
final class Platform { static final class Texture {
        private final Identifier id;
        Texture(Identifier id) {
            this.id = id;
        }
        public Identifier id() { return id; }
        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof Texture)) return false;
            Texture other = (Texture) value;
            return java.util.Objects.equals(id, other.id);
        }
        @Override public int hashCode() { return java.util.Objects.hash(id); }
}
    static long gameTime(Object candidate) { AbstractClientPlayer player = (AbstractClientPlayer) candidate; return player.level().getGameTime(); }
    static boolean onGround(Object candidate) { AbstractClientPlayer player = (AbstractClientPlayer) candidate; return player.onGround(); }
    static Texture loadTexture(String id, String file, InputStream in, int maxSize) throws IOException {
        NativeImage image = NativeImage.read(in);
        if (image.getWidth() > maxSize || image.getHeight() > maxSize) {
            image.close();
            throw new IOException(id + "/" + file + " is larger than " + maxSize);
        }
        Identifier location = Identifier.fromNamespaceAndPath("spectra_cosmetics", id + "/" + file);
        Minecraft.getInstance().getTextureManager().registerProvider(location, new net.minecraft.client.renderer.texture.ExternalTextureProvider(
                net.minecraft.client.renderer.texture.TextureResources.from2dImage(() -> "Spectra " + id + "/" + file, image)));
        return new Texture(location);
    }
    static void say(String message) { if (Minecraft.getInstance().player == null) return; Minecraft.getInstance().player.sendSystemMessage(net.minecraft.network.chat.Component.literal(message)); }
    static java.util.UUID uuid(Object p) { return ((AbstractClientPlayer) p).getUUID(); }
    static int ticks(Object p) { return ((AbstractClientPlayer) p).tickCount; }
    static double verticalSpeed(Object p) { return ((AbstractClientPlayer) p).getDeltaMovement().y; }
    static boolean swinging(Object p) { return ((AbstractClientPlayer) p).isSwinging(); }
    static boolean crouching(Object p) { return ((AbstractClientPlayer) p).isCrouching(); }
    static int hurtTime(Object p) { return ((AbstractClientPlayer) p).hurtTime; }
    static boolean invisible(Object p) { return ((AbstractClientPlayer) p).isInvisible(); }
    static boolean spectator(Object p) { return ((AbstractClientPlayer) p).isSpectator(); }
    static boolean isLocal(Object p) { return p instanceof net.minecraft.client.player.LocalPlayer; }
    static java.nio.file.Path configDirectory(Object game) { return ((Minecraft) game).gameDirectory.toPath().resolve("config"); }
    static boolean canTick(Object game) { return ((Minecraft) game).level != null && !((Minecraft) game).isPaused(); }
    static Iterable<?> players(Object game) { return ((Minecraft) game).level.players(); }
    static void release(Texture texture) { Minecraft.getInstance().getTextureManager().release(texture.id()); }

    static boolean isPlayer(Object player) { return player instanceof AbstractClientPlayer; }
    static Object badgeName(Object name) {
        net.minecraft.network.chat.MutableComponent badge = net.minecraft.network.chat.Component.literal("\ue000").withStyle(style ->
            style.withFont(new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("spectra_cosmetics", "badge"))).withColor(net.minecraft.ChatFormatting.WHITE).withBold(false).withItalic(false));
        return net.minecraft.network.chat.Component.literal("").append(badge).append(" ").append((net.minecraft.network.chat.Component) name);
    }
    static boolean isName(Object player, Object name) { return ((AbstractClientPlayer) player).getDisplayName().getString().equals(((net.minecraft.network.chat.Component) name).getString()); }

    /** Top of the block's collision shape at x, y, z, 0 to 1.5, or -1 when nothing stops a mob there. */
    static double blockTop(Object raw, int x, int y, int z) {
        net.minecraft.world.level.Level level = ((AbstractClientPlayer) raw).level();
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
        net.minecraft.world.phys.shapes.VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? -1 : shape.max(net.minecraft.core.Direction.Axis.Y);
    }

    static net.minecraft.world.phys.Vec3 cameraPosition() { return Minecraft.getInstance().gameRenderer.mainCamera().position(); }

    /** The packed light a mob standing at x, y, z gets. */
    static int petLight(double x, double y, double z) {
        Minecraft game = Minecraft.getInstance();
        return net.minecraft.util.LightCoordsUtil.getLightCoords(game.level, new net.minecraft.core.BlockPos((int) Math.floor(x), (int) Math.floor(y + .25), (int) Math.floor(z)));
    }

    static float[] particleBasis(Object raw, float partialTick) {
        AbstractClientPlayer player = (AbstractClientPlayer) raw;
        net.minecraft.client.Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        return app.spectra.cosmetics.core.Particles.billboard(
            app.spectra.cosmetics.core.Particles.yaw(player.yBodyRotO, player.yBodyRot, partialTick), camera.yRot(), camera.xRot());
    }

    static double[] particleOrigin(Object raw, float partialTick) {
        AbstractClientPlayer p = (AbstractClientPlayer) raw;
        net.minecraft.world.phys.Vec3 v = p.getPosition(partialTick);
        return new double[] {v.x, v.y, v.z, app.spectra.cosmetics.core.Particles.yaw(p.yBodyRotO, p.yBodyRot, partialTick)};
    }
}
