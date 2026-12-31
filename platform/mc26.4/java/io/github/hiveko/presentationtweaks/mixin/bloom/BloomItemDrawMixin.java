package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomCreaturePipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemPipeline;
import io.github.hiveko.presentationtweaks.bloom.SeeThroughMarks;
import java.util.function.Function;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Bloom: the item mark draw is an extra draw, so if its pipeline is not there (it did not compile, for example
 * because a resource pack's item shader does not fit) the draw is left out: the item itself has already been drawn
 * by its own draw. The item glow then stays off until the resources are loaded again. This is found out before the
 * draw starts; an error inside a draw that did start is not caught here. Every other draw passes through untouched
 * after one type check.
 */
@Mixin(PreparedRenderType.class)
public abstract class BloomItemDrawMixin {
    @Shadow @Final private Function<OitStage, RenderPipeline> pipelineProvider;

    @Shadow private void draw(StagedVertexBuffer.ExecuteInfo info, RenderPass pass, RenderPipeline pipeline) {
        throw new AssertionError();
    }

    @WrapMethod(method = "draw")
    private void pt$guard(StagedVertexBuffer.ExecuteInfo info, RenderPass pass, RenderPipeline pipeline, Operation<Void> original) {
        // Decided before the game's draw starts: it opens a debug group first and only closes it at its end, so an
        // error caught around it would leave the render pass with a group open. A mark pipeline that is not there is
        // found here, by the lookup that answers null, and its draw is left out; nothing of the draw itself is caught.
        if (pipeline instanceof BloomItemPipeline && (BloomItemGlow.failure() || !BloomItemPipeline.ready(pipeline, pass.activeSubpass()))) return;
        // the creature mark draw is guarded the same way
        if (pipeline instanceof BloomCreaturePipeline && (BloomCreatureGlow.failure() || !BloomCreaturePipeline.ready(pipeline, pass.activeSubpass()))) return;
        original.call(info, pass, pipeline);
    }

    /**
     * Improved Transparency draws this three times, once for each stage. A mark has no pipeline there, and the game
     * would stop with an error: it is drawn once, in the last step, through the guarded draw above.
     */
    @WrapMethod(method = "drawFromBufferOit")
    private void pt$later(StagedVertexBuffer.ExecuteInfo info, OitStage stage, RenderPass pass, Operation<Void> original) {
        RenderPipeline mark = SeeThroughMarks.variant(this.pipelineProvider);
        if (mark == null) original.call(info, stage, pass);
        else SeeThroughMarks.later(stage, last -> this.draw(info, last, mark));
    }
}
