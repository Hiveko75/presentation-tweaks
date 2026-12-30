package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

/**
 * The game's sun and moon pipeline with this mod's fragment shader, which writes the bloom's mark
 * (shaders/core/bloom_sky_light.fsh). Everything else is the original's: blend, vertex format, bindings.
 */
public final class BloomSkyPipeline extends PipelineCopy {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/position_tex");
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_sky_light");
    /** The sun's variant: the same shader with a larger weight, so its halo reaches farther (Hiveko, 28 December). */
    private static final ShaderDefines SUN = ShaderDefines.builder().define("PT_SUN").build();
    private record Key(RenderPipeline base, WorldFormat format, boolean sun) {}
    /** The game draws both with one pipeline that never changes, so this holds two entries for each format. */
    private static final Map<Key, RenderPipeline> VARIANTS = new HashMap<>();

    private BloomSkyPipeline(Key key) {
        super(key.base(), PipelineChange.draw(key.base(), key.sun() ? "_pt_bloom_sun" : "_pt_bloom", SHADER, key.sun() ? SUN : null,
                key.format(), PipelineCopy.blend(key.base())));
    }

    /**
     * The pipeline to draw the sun or the moon with. The marking one only in a frame the bloom marks, with the
     * switch on, and only for the pipeline this shader was written for: the game's own fragment shader, one colour
     * target, and the blend that replaces the picture's alpha with the drawn one. Anything else (another mod's sun)
     * is drawn as it is, and so are both if the variant does not compile.
     */
    public static RenderPipeline select(RenderPipeline base, CelestialMark body) {
        if (body == CelestialMark.NONE || base == null || !BloomPass.marking() || BloomPass.skyFailure() || !BloomSettings.sunAndMoon()) return base;
        try {
            RenderPipeline variant = variant(base, BloomPass.format(), body == CelestialMark.SUN);
            if (variant == base || MarkSetup.compiles(variant)) return variant;
            BloomPass.skyFailed(new IllegalStateException("The bloom's sun and moon pipeline did not compile: " + variant.getLocation()));
        } catch (RuntimeException failure) {
            BloomPass.skyFailed(failure);
        }
        return base;
    }

    static RenderPipeline variant(RenderPipeline base, WorldFormat format, boolean sun) {
        if (format == null || !PipelineCopy.writesAlpha(base) || !GAME_SHADER.equals(base.getFragmentShader())
                || !PipelineCopy.blend(base).map(BlendFunction.OVERLAY::equals).orElse(false)) return base;
        return VARIANTS.computeIfAbsent(new Key(base, format, sun), BloomSkyPipeline::new);
    }
}
