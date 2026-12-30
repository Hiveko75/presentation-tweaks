package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BlockStateDefinitions;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Only the backing of a visible Glow Item Frame. The displayed item has its own mark and depth. */
public record BloomFrameGlow(BakedQuad face, int light) implements SubmitNodeCollector.CustomGeometryRenderer {
    private static final Identifier CENTRE = Identifier.withDefaultNamespace("block/glow_item_frame");

    /** {@code pose} is the one the frame's renderer was given; the turns after it are the renderer's own. */
    public static void submit(BlockRenderDispatcher blocks, Direction direction, Vec3 offset, int light, PoseStack pose, SubmitNodeCollector collector) {
        if (!BloomItemGlow.inWorld() || !BloomPass.marking() || !BloomSettings.items()) return;
        RenderType type = MarkTypes.frame(BloomDark.test());
        if (type == null) return;
        // The entity shader reads the light map directly. Exclude the frame's own block light.
        int sky = BloomCreatureGlow.markLight(null, light);
        var model = blocks.getBlockModel(BlockStateDefinitions.getItemFrameFakeState(true, false));
        pose.pushPose();
        try {
            pose.translate(-offset.x(), -offset.y(), -offset.z());
            pose.translate(direction.getStepX() * 0.46875, direction.getStepY() * 0.46875, direction.getStepZ() * 0.46875);
            boolean wall = direction.getAxis().isHorizontal();
            pose.mulPose(Axis.XP.rotationDegrees(wall ? 0f : -90f * direction.getAxisDirection().getStep()));
            pose.mulPose(Axis.YP.rotationDegrees(wall ? 180f - direction.toYRot() : 180f));
            pose.translate(-0.5f, -0.5f, -0.5f);
            for (var part : model.collectParts(RandomSource.create(42L))) {
                // The backing is unculled.
                for (var quad : part.getQuads(null)) {
                    if (CENTRE.equals(quad.sprite().contents().name())) {
                        collector.order(1).submitCustomGeometry(pose, type, new BloomFrameGlow(quad, sky));
                    }
                }
            }
        } finally {
            pose.popPose();
        }
    }

    @Override
    public void render(PoseStack.Pose pose, VertexConsumer target) {
        // An earlier callback may have failed after these backings were queued on the same buffer.
        if (BloomItemGlow.frameFailure()) return;
        try {
            target.putBulkData(pose, face, 1f, 1f, 1f, 1f, light, OverlayTexture.NO_OVERLAY);
        } catch (RuntimeException failure) {
            BloomItemGlow.failed(failure);
        }
    }
}
