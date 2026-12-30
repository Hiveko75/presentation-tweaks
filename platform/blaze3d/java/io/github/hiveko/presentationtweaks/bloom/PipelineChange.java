package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

/**
 * What a pipeline of the bloom does differently from the game's pipeline it is a copy of. Everything not named here
 * (vertex stage, vertex format, bindings, depth test) stays the original's; {@code PipelineCopy} makes the copy.
 *
 * @param fragment the fragment shader, or null for the original's
 * @param defines  shader defines to add, or null
 * @param format   the world picture's format, or null for a copy that is never drawn
 * @param markOnly only the alpha is written, and no depth
 */
record PipelineChange(String suffix, Identifier fragment, ShaderDefines defines, WorldFormat format,
                      Optional<BlendFunction> blend, boolean markOnly, boolean cull) {
    /** A draw of its own that writes nothing but the mark. */
    static PipelineChange mark(RenderPipeline base, String suffix, Identifier fragment, ShaderDefines defines, WorldFormat format, boolean cull) {
        return new PipelineChange(suffix + format.suffix(), fragment, defines, format, Optional.empty(), true, cull);
    }

    /** The original draw, which writes the mark along with its colours. */
    static PipelineChange draw(RenderPipeline base, String suffix, Identifier fragment, ShaderDefines defines, WorldFormat format, Optional<BlendFunction> blend) {
        return new PipelineChange(suffix + format.suffix(), fragment, defines, format, blend, false, base.isCull());
    }

    /**
     * The pictures of the original that the copy reads. A mark needs the texture for its shape, and the light map
     * only where it glows in the dark alone; the game writes a warning to the log for each one that is named and not
     * read, for each pipeline.
     */
    List<String> samplers(List<String> original) {
        if (!markOnly) return original;
        boolean light = defines != null && defines.flags().contains("PT_BLOOM_DARK");
        return original.stream().filter(name -> name.equals("Sampler0") || light && name.equals("Sampler2")).toList();
    }

    /** Another name and nothing else. */
    static PipelineChange name(RenderPipeline base, String suffix) {
        return new PipelineChange(suffix, null, null, null, Optional.empty(), false, base.isCull());
    }
}
