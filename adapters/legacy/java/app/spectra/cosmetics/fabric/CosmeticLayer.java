package app.spectra.cosmetics.fabric;

import app.spectra.cosmetics.core.Animator;
import app.spectra.cosmetics.core.Part;
import app.spectra.cosmetics.core.Pose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/** Copies the pose the game gave the player and draws the cosmetics on it. */
public final class CosmeticLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final double MAX_DISTANCE = 64;

    public CosmeticLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch) {
        if (Cosmetics.broken() || player.isInvisible() || player.isSpectator()) return;
        Worn worn = Cosmetics.wornBy(player);
        if (worn.isEmpty()) return;
        if (Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(player) > MAX_DISTANCE * MAX_DISTANCE) return;
        try {
            PlayerModel<AbstractClientPlayer> model = getParentModel();
            Pose pose = new Pose();
            copy(pose, Part.HEAD, model.head);
            copy(pose, Part.BODY, model.body);
            copy(pose, Part.RIGHT_ARM, model.rightArm);
            copy(pose, Part.LEFT_ARM, model.leftArm);
            copy(pose, Part.RIGHT_LEG, model.rightLeg);
            copy(pose, Part.LEFT_LEG, model.leftLeg);

            int overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
            float now = (player.tickCount + partialTick) / 20;
            PoseStack.Pose matrix = stack.last();
            for (Worn.Item item : worn.items()) {
                Cosmetic cosmetic = item.cosmetic();
                Animator animator = item.animator();
                item.update(player, partialTick, limbSwing, limbSwingAmount);
                draw(cosmetic.model(), animator, pose, matrix, buffers.getBuffer((cosmetic.model().translucent() ? RenderType.entityTranslucent(cosmetic.texture().id()) : RenderType.entityCutoutNoCull(cosmetic.texture().id()))), light, overlay);
                // Inside out, so only back faces culled leaves the rim visible.
                if (cosmetic.outline() != null) draw(cosmetic.outline(), animator, pose, matrix, buffers.getBuffer(RenderType.entityCutout(cosmetic.outlineTexture().id())), light, overlay);
                if (cosmetic.emissive() != null) {
                    draw(cosmetic.model(), animator, pose, matrix, buffers.getBuffer(RenderApi.emissive(cosmetic.emissive())), LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                }
                app.spectra.cosmetics.core.Particles.Frame particles = item.particleFrame(player, partialTick);
                if (particles.count() > 0) drawParticles(particles, matrix, buffers.getBuffer(RenderApi.emissive(cosmetic.particleTexture())));
            }
        } catch (Throwable t) {
            Cosmetics.fail("drawing", t);
        }
    }

    /** Pets stand in the world: drawn after its entities, in the light where they stand. */
    public static void drawPets(PoseStack stack, float partialTick) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null) return;
        net.minecraft.world.phys.Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        MultiBufferSource.BufferSource buffers = game.renderBuffers().bufferSource();
        Pets.draw(game, camera.x, camera.y, camera.z, partialTick, (pet, x, y, z) -> {
            stack.pushPose();
            try {
                stack.translate(x - camera.x, y - camera.y, z - camera.z);
                stack.scale(-.9375f, -.9375f, .9375f);
                stack.translate(0, -1.501, 0);
                int light = Platform.petLight(x, y, z), overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
                Cosmetic cosmetic = pet.cosmetic();
                Animator animator = pet.animator();
                Pose pose = new Pose();
                PoseStack.Pose matrix = stack.last();
                draw(cosmetic.model(), animator, pose, matrix, buffers.getBuffer((cosmetic.model().translucent() ? RenderType.entityTranslucent(cosmetic.texture().id()) : RenderType.entityCutoutNoCull(cosmetic.texture().id()))), light, overlay);
                if (cosmetic.outline() != null) draw(cosmetic.outline(), animator, pose, matrix, buffers.getBuffer(RenderType.entityCutout(cosmetic.outlineTexture().id())), light, overlay);
                if (cosmetic.emissive() != null) {
                    draw(cosmetic.model(), animator, pose, matrix, buffers.getBuffer(RenderApi.emissive(cosmetic.emissive())), LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                }
            } finally {
                stack.popPose();
            }
        });
    }

    private static void draw(app.spectra.cosmetics.core.Model model, Animator animator, Pose pose, PoseStack.Pose matrix, VertexConsumer out, int light, int overlay) {
        if (Cosmetics.broken()) return;
        try {
            model.draw(pose, animator.bones(), (x, y, z, u, v, nx, ny, nz) ->
                    out.vertex(matrix.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(overlay).uv2(light).normal(matrix.normal(), nx, ny, nz).endVertex());
            Cosmetics.rendered();
        } catch (Throwable t) { Cosmetics.fail("drawing vertices", t); }
    }

    private static void copy(Pose pose, Part part, ModelPart from) {
        pose.set(part, from.x, from.y, from.z, from.xRot, from.yRot, from.zRot);
    }

    private static void drawParticles(app.spectra.cosmetics.core.Particles.Frame particles, PoseStack.Pose matrix, VertexConsumer out) {
        particles.draw((x, y, z, u, v, argb) -> out.vertex(matrix.pose(), x, y, z).color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24)).uv(u, v).overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(matrix.normal(), 0, 1, 0).endVertex());
        Cosmetics.particlesRendered(particles.count());
    }
}
