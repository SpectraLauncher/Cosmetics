package app.spectra.cosmetics.fabric;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.entity.Entity;
import java.io.InputStream;
import java.io.IOException;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
final class Platform {
    static final class Texture {
        private final Identifier id; private final int glId;
        Texture(Identifier id, int glId) { this.id=id; this.glId=glId; }
        Identifier id() { return id; } int glId() { return glId; }
    }
    static Texture loadTexture(String id, String file, InputStream in, int maxSize) throws IOException {
        BufferedImage image = ImageIO.read(in);
        if (image == null || image.getWidth() > maxSize || image.getHeight() > maxSize) throw new IOException("Invalid or oversized texture: " + id + "/" + file);
        Identifier location = new Identifier("spectra_cosmetics", id + "/" + file);
        NativeImageBackedTexture texture = new NativeImageBackedTexture(image);
        MinecraftClient.getInstance().getTextureManager().loadTexture(location, texture);
        return new Texture(location, texture.getGlId());
    }
    static void release(Texture texture) { MinecraftClient.getInstance().getTextureManager().close(texture.id()); }
    static java.util.UUID uuid(Object p) { return ((Entity)p).getUuid(); }
    static int ticks(Object p) { return ((Entity)p).ticksAlive; }
    static double verticalSpeed(Object p) { return ((Entity)p).velocityY; }
    static boolean onGround(Object p) { return ((Entity)p).onGround; }
    static boolean swinging(Object p) { return ((AbstractClientPlayerEntity)p).handSwinging; }
    static boolean crouching(Object p) { return ((Entity)p).isSneaking(); }
    static int hurtTime(Object p) { return ((AbstractClientPlayerEntity)p).hurtTime; }
    static boolean invisible(Object p) { return ((Entity)p).isInvisible(); }
    static boolean spectator(Object p) { return ((AbstractClientPlayerEntity)p).isSpectator(); }
    static boolean isLocal(Object p) { return p == MinecraftClient.getInstance().player; }
    static long gameTime(Object p) { return ((Entity)p).world.getLastUpdateTime(); }
    static java.nio.file.Path configDirectory(Object game) { return ((MinecraftClient)game).runDirectory.toPath().resolve("config"); }
    static boolean canTick(Object game) { return ((MinecraftClient)game).world != null && !((MinecraftClient)game).isPaused(); }
    static Iterable<?> players(Object game) { return ((MinecraftClient)game).world.playerEntities; }
    static void say(String message) {
        MinecraftClient game = MinecraftClient.getInstance();
        if (game.player != null) game.inGameHud.getChatHud().addMessage(new net.minecraft.text.LiteralText(message));
    }

    static boolean isPlayer(Object player) { return player instanceof AbstractClientPlayerEntity; }
    static Object badgeName(Object name) { return name; }
    static boolean isName(Object player, Object name) { return ((AbstractClientPlayerEntity) player).getName().asFormattedString().equals(name); }

    /** Top of the block's collision box at x, y, z, 0 to 1.5, or -1 when nothing stops a mob there. */
    static double blockTop(Object p, int x, int y, int z) {
        net.minecraft.world.World world = ((Entity) p).world;
        net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(x, y, z);
        net.minecraft.block.BlockState state = world.getBlockState(pos);
        net.minecraft.util.math.Box box = state.getBlock().getCollisionBox(world, pos, state);
        return box == null ? -1 : box.maxY - y;
    }

    /** The packed light a mob standing at x, y, z gets. */
    static int petLight(double x, double y, double z) {
        return MinecraftClient.getInstance().world.getLight(new net.minecraft.util.math.BlockPos((int) Math.floor(x), (int) Math.floor(y + .25), (int) Math.floor(z)), 0);
    }

    static float[] particleBasis(Object raw, float partialTick) {
        AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) raw;
        MinecraftClient game = MinecraftClient.getInstance();
        net.minecraft.client.render.entity.EntityRenderDispatcher camera = game.getEntityRenderManager();
        return app.spectra.cosmetics.core.Particles.billboard(
            app.spectra.cosmetics.core.Particles.yaw(player.prevBodyYaw, player.bodyYaw, partialTick),
            camera.yaw, camera.pitch * (game.options.perspective == 2 ? -1 : 1));
    }

    static double[] particleOrigin(Object raw, float partialTick) {
        AbstractClientPlayerEntity p = (AbstractClientPlayerEntity) raw;
        return new double[] {p.prevX + (p.x-p.prevX)*partialTick, p.prevY + (p.y-p.prevY)*partialTick,
            p.prevZ + (p.z-p.prevZ)*partialTick, app.spectra.cosmetics.core.Particles.yaw(p.prevBodyYaw, p.bodyYaw, partialTick)};
    }
}
