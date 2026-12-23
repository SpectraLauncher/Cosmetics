package app.spectra.cosmetics.fabric;

import app.spectra.cosmetics.core.Part;
import app.spectra.cosmetics.core.Pose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;

/** Reads only the extracted state and a private copy of the player's model pose. */
public final class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

    @Override
    public void submit(PoseStack stack, SubmitNodeCollector queue, int light, AvatarRenderState state, float headYaw, float headPitch) {
        if (Cosmetics.broken() || state.isInvisible || state.isSpectator) return;
        CosmeticFrame frame = ((FrameCarrier) state).spectraCosmetics$frame();
        if (frame.items().isEmpty()) return;
        try {
            PlayerModel model = getParentModel();
            Pose pose = new Pose();
            copy(pose, Part.HEAD, model.head);
            copy(pose, Part.BODY, model.body);
            copy(pose, Part.RIGHT_ARM, model.rightArm);
            copy(pose, Part.LEFT_ARM, model.leftArm);
            copy(pose, Part.RIGHT_LEG, model.rightLeg);
            copy(pose, Part.LEFT_LEG, model.leftLeg);
            int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
            for (CosmeticFrame.Item item : frame.items()) {
                Cosmetic cosmetic = item.cosmetic();
                queue.submitCustomGeometry(stack, RenderApi.cutout(cosmetic.texture(), cosmetic.model().translucent()),
                        (matrix, out) -> draw(cosmetic.model(), item.bones(), pose, matrix, out, light, overlay));
                // Inside out, so only back faces culled leaves the rim visible.
                if (cosmetic.outline() != null) queue.submitCustomGeometry(stack, RenderApi.outline(cosmetic.outlineTexture()),
                        (matrix, out) -> draw(cosmetic.outline(), item.bones(), pose, matrix, out, light, overlay));
                if (cosmetic.emissive() != null) {
                    // A later submit group is essential: grouping by render type otherwise
                    // lets an opaque base pass overwrite another cosmetic's glow.
                    queue.order(1).submitCustomGeometry(stack, RenderApi.emissive(cosmetic.emissive()),
                            (matrix, out) -> draw(cosmetic.model(), item.bones(), pose, matrix, out, LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY));
                }
                app.spectra.cosmetics.core.Particles.Frame particles = item.particles();
                if (particles.count() > 0) queue.order(2).submitCustomGeometry(stack, RenderApi.emissive(cosmetic.particleTexture()),
                    (matrix, out) -> drawParticles(particles, matrix, out));
            }
        } catch (Throwable t) { Cosmetics.fail("drawing", t); }
    }

    /** Pets stand in the world: submitted after its entities, in the light where they stand. */
    public static void drawPets(PoseStack stack, SubmitNodeCollector queue) {
        net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
        if (game.level == null) return;
        net.minecraft.world.phys.Vec3 camera = Platform.cameraPosition();
        Pets.draw(game, camera.x, camera.y, camera.z, game.getDeltaTracker().getGameTimeDeltaPartialTick(false), (pet, x, y, z) -> {
            stack.pushPose();
            try {
                stack.translate(x - camera.x, y - camera.y, z - camera.z);
                stack.scale(-.9375f, -.9375f, .9375f);
                stack.translate(0, -1.501, 0);
                int light = Platform.petLight(x, y, z), overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
                Cosmetic cosmetic = pet.cosmetic();
                // Drawn later, from a copy.
                float[] bones = pet.animator().bones().clone();
                Pose pose = new Pose();
                queue.submitCustomGeometry(stack, RenderApi.cutout(cosmetic.texture(), cosmetic.model().translucent()),
                        (matrix, out) -> draw(cosmetic.model(), bones, pose, matrix, out, light, overlay));
                if (cosmetic.outline() != null) queue.submitCustomGeometry(stack, RenderApi.outline(cosmetic.outlineTexture()),
                        (matrix, out) -> draw(cosmetic.outline(), bones, pose, matrix, out, light, overlay));
                if (cosmetic.emissive() != null) queue.order(1).submitCustomGeometry(stack, RenderApi.emissive(cosmetic.emissive()),
                        (matrix, out) -> draw(cosmetic.model(), bones, pose, matrix, out, 0xF000F0, overlay));
            } finally {
                stack.popPose();
            }
        });
    }

    private static void draw(app.spectra.cosmetics.core.Model model, float[] bones, Pose pose, PoseStack.Pose matrix, VertexConsumer out, int light, int overlay) {
        if (Cosmetics.broken()) return;
        try {
            model.draw(pose, bones, (x, y, z, u, v, nx, ny, nz) ->
                    out.addVertex(matrix, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(matrix, nx, ny, nz));
            Cosmetics.rendered();
        } catch (Throwable t) { Cosmetics.fail("drawing vertices", t); }
    }
    private static void copy(Pose pose, Part part, ModelPart from) { pose.set(part, from.x, from.y, from.z, from.xRot, from.yRot, from.zRot); }

    private static void drawParticles(app.spectra.cosmetics.core.Particles.Frame particles, PoseStack.Pose matrix, VertexConsumer out) {
        particles.draw((x, y, z, u, v, argb) -> out.addVertex(matrix, x, y, z).setColor(argb).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(matrix, 0, 1, 0));
        Cosmetics.particlesRendered(particles.count());
    }
}
