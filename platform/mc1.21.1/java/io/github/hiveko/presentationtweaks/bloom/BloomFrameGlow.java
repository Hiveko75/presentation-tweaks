package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.Vec3;

/** Bloom: only the backing of a visible Glow Item Frame. The displayed item has its own mark and depth. */
public final class BloomFrameGlow {
    private static final ResourceLocation CENTRE = ResourceLocation.withDefaultNamespace("block/glow_item_frame");
    private static final ModelResourceLocation MODEL = ModelResourceLocation.vanilla("glow_item_frame", "map=false");

    private BloomFrameGlow() {}

    /** {@code pose} is the one the frame's renderer was given; the turns after it are the renderer's own. */
    public static void mark(BlockRenderDispatcher blocks, ItemFrame frame, Vec3 offset, int light, PoseStack pose) {
        if (!BloomItemGlow.inWorld() || !BloomPass.marking() || !BloomSettings.items() || BloomItemGlow.frameFailure()
                || frame.getType() != EntityType.GLOW_ITEM_FRAME || frame.isInvisible()
                || frame.getFramedMapId(frame.getItem()) != null) return;
        MarkType type = BloomItemGlow.frame(BloomDark.test());
        // The shader reads the light map directly. Exclude the frame's own block light.
        int sky = PlaceLight.skyOnly(light);
        Direction direction = frame.getDirection();
        pose.pushPose();
        try {
            pose.translate(-offset.x(), -offset.y(), -offset.z());
            pose.translate(direction.getStepX() * 0.46875, direction.getStepY() * 0.46875, direction.getStepZ() * 0.46875);
            pose.mulPose(Axis.XP.rotationDegrees(frame.getXRot()));
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - frame.getYRot()));
            pose.translate(-0.5F, -0.5F, -0.5F);
            var model = blocks.getBlockModelShaper().getModelManager().getModel(MODEL);
            VertexConsumer marks = null;
            // The backing is unculled.
            for (BakedQuad quad : model.getQuads(null, null, RandomSource.create(42L))) {
                if (!CENTRE.equals(quad.getSprite().contents().name())) continue;
                if (marks == null) marks = MarkQueue.buffer(type);
                marks.putBulkData(pose.last(), quad, 1f, 1f, 1f, 1f, sky, OverlayTexture.NO_OVERLAY);
            }
        } finally {
            pose.popPose();
        }
    }
}
