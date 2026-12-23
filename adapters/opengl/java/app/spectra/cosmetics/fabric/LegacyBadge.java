package app.spectra.cosmetics.fabric;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Uses the same billboard and visibility pass as the already-visible legacy label. */
public final class LegacyBadge {
    private static Platform.Texture texture;
    private LegacyBadge() {}
    public static void draw(Object candidate, String name, double x, double y, double z, int distance) {
        if (!Cosmetics.hasBadge(candidate)) return;
        AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) candidate;
        if (!name.equals(player.getName().asFormattedString())) return;
        MinecraftClient game = MinecraftClient.getInstance();
        if (game.player == null || player.squaredDistanceTo(game.player) > distance * distance) return;
        try {
            if (texture == null) {
                try (java.io.InputStream input = LegacyBadge.class.getResourceAsStream("/assets/spectra_cosmetics/textures/font/launcher.png")) {
                    texture = Platform.loadTexture("launcher", "badge.png", input, 32);
                }
            }
            EntityRenderDispatcher dispatcher = game.getEntityRenderManager();
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS); GL11.glPushMatrix();
            try {
                GL11.glTranslated(x, y + player.height + 0.5, z);
                GL11.glRotatef(-dispatcher.yaw, 0, 1, 0);
                GL11.glRotatef(dispatcher.pitch * (game.options.perspective == 2 ? -1 : 1), 1, 0, 0);
                GL11.glScalef(-0.02666667f, -0.02666667f, 0.02666667f);
                if (player.isSneaking()) GL11.glTranslatef(0, 9.374999f, 0);
                GL11.glDisable(GL11.GL_LIGHTING); GL11.glDisable(GL11.GL_CULL_FACE);
                GL13.glActiveTexture(GL13.GL_TEXTURE1); GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND); GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false); GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.glId());
                float left = -game.textRenderer.getStringWidth(name) / 2f - 10;
                if (!player.isSneaking()) { GL11.glDisable(GL11.GL_DEPTH_TEST); quad(left, 0.25f); }
                GL11.glEnable(GL11.GL_DEPTH_TEST); quad(left, player.isSneaking() ? 0.5f : 1);
                Nameplate.recorded();
            } finally { GL11.glPopMatrix(); GL11.glPopAttrib(); }
        } catch (java.io.IOException | RuntimeException error) { Cosmetics.fail("drawing the legacy name badge", error); }
    }
    private static void quad(float x, float alpha) {
        GL11.glColor4f(1, 1, 1, alpha); GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0, 0); GL11.glVertex3f(x, 0, 0);
        GL11.glTexCoord2f(0, 1); GL11.glVertex3f(x, 8, 0);
        GL11.glTexCoord2f(1, 1); GL11.glVertex3f(x + 8, 8, 0);
        GL11.glTexCoord2f(1, 0); GL11.glVertex3f(x + 8, 0, 0); GL11.glEnd();
    }
}
