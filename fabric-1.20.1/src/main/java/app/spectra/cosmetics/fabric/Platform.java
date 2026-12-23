package app.spectra.cosmetics.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.io.InputStream;

/** The small texture/entity API boundary for Minecraft 1.20.1. */
final class Platform { static final class Texture {
        private final ResourceLocation id;
        Texture(ResourceLocation id) {
            this.id = id;
        }
        public ResourceLocation id() { return id; }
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
        ResourceLocation location = new ResourceLocation("spectra_cosmetics", id + "/" + file);
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        return new Texture(location);
    }
    static void say(String message) { if (Minecraft.getInstance().player == null) return; Minecraft.getInstance().gui.getChat().addMessage(net.minecraft.network.chat.Component.literal(message)); }
    static void vertex(com.mojang.blaze3d.vertex.VertexConsumer out, com.mojang.blaze3d.vertex.PoseStack.Pose matrix,
                       float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int overlay) {
        out.vertex(matrix.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(overlay).uv2(light).normal(matrix.normal(), nx, ny, nz).endVertex();
    }
    static java.util.UUID uuid(Object p) { return ((AbstractClientPlayer) p).getUUID(); }
    static int ticks(Object p) { return ((AbstractClientPlayer) p).tickCount; }
    static double verticalSpeed(Object p) { return ((AbstractClientPlayer) p).getDeltaMovement().y; }
    static boolean swinging(Object p) { return ((AbstractClientPlayer) p).swinging; }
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
            style.withFont(new ResourceLocation("spectra_cosmetics", "badge")).withColor(net.minecraft.ChatFormatting.WHITE).withBold(false).withItalic(false));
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

    /** The packed light a mob standing at x, y, z gets. */
    static int petLight(double x, double y, double z) {
        Minecraft game = Minecraft.getInstance();
        return net.minecraft.client.renderer.LevelRenderer.getLightColor(game.level, new net.minecraft.core.BlockPos((int) Math.floor(x), (int) Math.floor(y + .25), (int) Math.floor(z)));
    }

    static float[] particleBasis(Object raw, float partialTick) {
        AbstractClientPlayer player = (AbstractClientPlayer) raw;
        net.minecraft.client.Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return app.spectra.cosmetics.core.Particles.billboard(
            app.spectra.cosmetics.core.Particles.yaw(player.yBodyRotO, player.yBodyRot, partialTick), camera.getYRot(), camera.getXRot());
    }

    static void particleVertex(com.mojang.blaze3d.vertex.VertexConsumer out, com.mojang.blaze3d.vertex.PoseStack.Pose matrix, float x, float y, float z, float u, float v, int argb) {
        out.vertex(matrix.pose(), x, y, z).color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, argb >>> 24).uv(u, v).overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(matrix.normal(), 0, 1, 0).endVertex();
    
    }

    static double[] particleOrigin(Object raw, float partialTick) {
        AbstractClientPlayer p = (AbstractClientPlayer) raw;
        net.minecraft.world.phys.Vec3 v = p.getPosition(partialTick);
        return new double[] {v.x, v.y, v.z, app.spectra.cosmetics.core.Particles.yaw(p.yBodyRotO, p.yBodyRot, partialTick)};
    }
}
