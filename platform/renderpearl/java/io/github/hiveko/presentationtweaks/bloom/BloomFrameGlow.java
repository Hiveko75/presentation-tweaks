package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomFrameAccess;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;

/** Only the backing of a visible Glow Item Frame. The displayed item has its own mark and depth. */
public record BloomFrameGlow(BakedQuad face, int light) implements SubmitNodeCollector.CustomGeometryRenderer {
    private static final Identifier CENTRE = Identifier.withDefaultNamespace("block/glow_item_frame");

    public static void submit(BloomFrameAccess model, int light, PoseStack pose, SubmitNodeCollector collector) {
        if (!BloomItemGlow.inWorld() || BloomItemGlow.failure() || !BloomPass.marking() || !BloomSettings.items()) return;
        var parts = model.pt$parts();
        if (parts == null || parts.isEmpty()) return;
        var type = MarkTypes.frame(BloomDark.test());
        if (type == null) return;

        var transform = model.pt$transform();
        if (transform != null) pose.pushPose();
        try {
            if (transform != null) pose.mulPose(transform);
            // The entity shader reads the light map directly. Exclude the frame's own block light.
            submitBacking(parts, BloomCreatureGlow.markLight(null, light), pose, collector, type);
        } finally {
            if (transform != null) pose.popPose();
        }
    }

    private static void submitBacking(List<BlockStateModelPart> parts, int light, PoseStack pose,
                                      SubmitNodeCollector collector, RenderType type) {
        for (var part : parts) {
            // The front backing is unculled. Sodium can put the rear face in the south culling group.
            for (var quad : part.getQuads(null)) {
                if (CENTRE.equals(quad.materialInfo().sprite().contents().name())) {
                    collector.order(1).submitCustomGeometry(pose, type, new BloomFrameGlow(quad, light));
                }
            }
        }
    }

    @Override
    public void render(PoseStack.Pose pose, VertexConsumer target) {
        // An earlier callback may have failed after these backings were queued on the same buffer.
        if (BloomItemGlow.failure()) return;
        try {
            var instance = new QuadInstance();
            instance.setColor(-1);
            instance.setLightCoords(light);
            instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
            target.putBakedQuad(pose, face, instance);
        } catch (RuntimeException failure) {
            BloomItemGlow.failed(failure);
        }
    }
}
