package app.spectra.cosmetics.fabric;

import app.spectra.cosmetics.core.Part;
import app.spectra.cosmetics.core.Pose;
import app.spectra.cosmetics.core.Animator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.ModelPart;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Fixed-function renderer. Raw GL changes are enclosed so Minecraft's state cache stays untouched. */
public final class CosmeticLayer implements FeatureRenderer<AbstractClientPlayerEntity> {
    private final PlayerEntityRenderer renderer;
    public CosmeticLayer(PlayerEntityRenderer renderer) { this.renderer = renderer; }
    @Override public boolean combineTextures() { return false; }
    @Override public void render(AbstractClientPlayerEntity player, float limbSwing, float limbAmount, float partialTick,
                                 float age, float headYaw, float headPitch, float scale) {
        if (Cosmetics.broken() || Platform.invisible(player) || Platform.spectator(player)) return;
        if (MinecraftClient.getInstance().player == null || player.squaredDistanceTo(MinecraftClient.getInstance().player) > 64 * 64) return;
        Worn worn = Cosmetics.wornBy(player);
        if (worn.isEmpty()) return;
        PlayerEntityModel model = renderer.getModel();
        Pose pose = new Pose();
        copy(pose, Part.HEAD, model.head); copy(pose, Part.BODY, model.body);
        copy(pose, Part.RIGHT_ARM, model.rightArm); copy(pose, Part.LEFT_ARM, model.leftArm);
        copy(pose, Part.RIGHT_LEG, model.rightLeg); copy(pose, Part.LEFT_LEG, model.leftLeg);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1f);
            GL11.glColor4f(1, 1, 1, 1);
            float now = (Platform.ticks(player) + partialTick) / 20f;
            for (Worn.Item item : worn.items()) {
                Cosmetic cosmetic = item.cosmetic(); Animator animator = item.animator();
                item.update(player, partialTick, limbSwing, limbAmount);
                if (cosmetic.model().translucent()) {
                    GL11.glEnable(GL11.GL_BLEND); GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GL11.glAlphaFunc(GL11.GL_GREATER, .001f);
                } else { GL11.glDisable(GL11.GL_BLEND); GL11.glAlphaFunc(GL11.GL_GREATER, .1f); }
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, cosmetic.texture().glId());
                draw(cosmetic.model(), animator, pose);
                if (cosmetic.outline() != null) {
                    // Inside out, so only back faces culled leaves the rim visible.
                    GL11.glEnable(GL11.GL_CULL_FACE);
                    GL11.glCullFace(GL11.GL_BACK);
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, cosmetic.outlineTexture().glId());
                    draw(cosmetic.outline(), animator, pose);
                    GL11.glDisable(GL11.GL_CULL_FACE);
                }
            }
            // Draw every base first, then every glow; no base texture can cover a glow pass.
            GL11.glDisable(GL11.GL_LIGHTING);
            GL13.glActiveTexture(GL13.GL_TEXTURE1); GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            for (Worn.Item item : worn.items()) {
                if (item.cosmetic().emissive() == null) continue;
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, item.cosmetic().emissive().glId());
                draw(item.cosmetic().model(), item.animator(), pose);
            }
            for (Worn.Item item : worn.items()) {
                app.spectra.cosmetics.core.Particles.Frame particles = item.particleFrame(player, partialTick);
                if (particles.count() == 0) continue;
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, item.cosmetic().particleTexture().glId());
                GL11.glBegin(GL11.GL_QUADS);
                try {
                    particles.draw((x, y, z, u, v, argb) -> {
                        GL11.glColor4f(((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
                        GL11.glTexCoord2f(u, v); GL11.glVertex3f(x, y, z);
                    });
                } finally { GL11.glEnd(); }
                Cosmetics.particlesRendered(particles.count());
            }
        } catch (Throwable failure) { Cosmetics.fail("drawing legacy OpenGL", failure); }
        finally { GL11.glPopAttrib(); }
    }
    /** Pets stand in the world: drawn after its entities, in the light where they stand. */
    public static void drawPets(float partialTick) {
        MinecraftClient game = MinecraftClient.getInstance();
        if (game.world == null) return;
        net.minecraft.client.render.entity.EntityRenderDispatcher view = game.getEntityRenderManager();
        double cx = view.cameraX, cy = view.cameraY, cz = view.cameraZ;
        Pets.draw(game, cx, cy, cz, partialTick, (pet, x, y, z) -> {
            GL11.glPushMatrix();
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            try {
                GL11.glTranslated(x - cx, y - cy, z - cz);
                GL11.glScalef(-.9375f, -.9375f, .9375f);
                GL11.glTranslated(0, -1.501, 0);
                int light = Platform.petLight(x, y, z);
                GL13.glMultiTexCoord2f(GL13.GL_TEXTURE1, light & 0xFFFF, light >>> 16);
                GL11.glEnable(GL11.GL_LIGHTING); GL11.glEnable(GL11.GL_LIGHT0); GL11.glEnable(GL11.GL_LIGHT1);
                GL11.glEnable(GL11.GL_COLOR_MATERIAL); GL11.glEnable(GL11.GL_NORMALIZE);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glColor4f(1, 1, 1, 1);
                Cosmetic cosmetic = pet.cosmetic(); Animator animator = pet.animator(); Pose pose = new Pose();
                if (cosmetic.model().translucent()) {
                    GL11.glEnable(GL11.GL_BLEND); GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GL11.glAlphaFunc(GL11.GL_GREATER, .001f);
                } else { GL11.glDisable(GL11.GL_BLEND); GL11.glAlphaFunc(GL11.GL_GREATER, .1f); }
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, cosmetic.texture().glId());
                draw(cosmetic.model(), animator, pose);
                if (cosmetic.outline() != null) {
                    GL11.glEnable(GL11.GL_CULL_FACE);
                    GL11.glCullFace(GL11.GL_BACK);
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, cosmetic.outlineTexture().glId());
                    draw(cosmetic.outline(), animator, pose);
                    GL11.glDisable(GL11.GL_CULL_FACE);
                }
                if (cosmetic.emissive() != null) {
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL13.glActiveTexture(GL13.GL_TEXTURE1); GL11.glDisable(GL11.GL_TEXTURE_2D);
                    GL13.glActiveTexture(GL13.GL_TEXTURE0);
                    GL11.glEnable(GL11.GL_BLEND);
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GL11.glDepthMask(false);
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, cosmetic.emissive().glId());
                    draw(cosmetic.model(), animator, pose);
                }
            } finally {
                GL11.glPopAttrib();
                GL11.glPopMatrix();
            }
        });
    }

    private static void draw(app.spectra.cosmetics.core.Model model, Animator animator, Pose pose) {
        GL11.glBegin(GL11.GL_QUADS);
        try {
            model.draw(pose, animator.bones(), (x,y,z,u,v,nx,ny,nz) -> {
                GL11.glNormal3f(nx,ny,nz); GL11.glTexCoord2f(u,v); GL11.glVertex3f(x,y,z);
            });
        } finally { GL11.glEnd(); }
        Cosmetics.rendered();
    }
    private static void copy(Pose pose, Part part, ModelPart from) {
        pose.set(part, from.pivotX, from.pivotY, from.pivotZ, from.posX, from.posY, from.posZ);
    }
}
