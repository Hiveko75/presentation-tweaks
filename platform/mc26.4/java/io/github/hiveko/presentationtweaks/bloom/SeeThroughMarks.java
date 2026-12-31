package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom with Improved Transparency. That mode draws everything see-through three times into pictures of its own and
 * lays the result over the world in one last step (the composite), which also writes the nearest see-through depth.
 *
 * <p>Marks of solid things (terrain, torches, flames, the sun) are in the picture before that and fade by how much
 * the see-through things in front of them cover, as they do in the ordinary mode. Marks of see-through things (mob
 * eyes, see-through parts of items, fireflies, sparks) cannot go into the three stages. They are noted in the first
 * one and drawn inside the last step, where the depth is still that of the solid world and the shader can ask how
 * much light gets through what is in front ({@code PT_BLOOM_OIT}). The game's step is then drawn in two halves, first
 * its colour, then, behind the marks, its depth. A frame without such marks is drawn exactly as the game draws it.</p>
 *
 * <p>Render thread only.</p>
 */
public final class SeeThroughMarks {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    /** Item and creature marks. Each keeps the stronger value ({@link MarkSetup#STRONGEST}), so their order does not matter. */
    private static final List<Consumer<RenderPass>> LATER = new ArrayList<>();
    /** Particle marks. They add to what is there, so they come behind all of the others, whatever was handed on first. */
    private static final List<Consumer<RenderPass>> PARTICLES = new ArrayList<>();
    private static RenderPipeline colour, depth;
    private static boolean failure = false;
    /** The first stage asked for the glow layer's pipeline: there are such particles in this group. */
    private static boolean glowAsked = false;
    /** While the particles are drawn again for their marks: the marking pipeline. */
    private static RenderPipeline particleMarkPipeline;
    /** The pipeline handed out last was {@link #particleMarkPipeline}. */
    private static boolean glowNext = false;

    private SeeThroughMarks() {}

    /** Bloom does not pause on this version. */
    public static boolean pausesBloom(Minecraft mc) { return false; }

    /** Marks of a frame that never came to its last step are dropped. */
    public static void beginFrame() { clear(); }

    public static void reloaded() {
        failure = false;
        clear();
    }

    private static void clear() {
        LATER.clear();
        PARTICLES.clear();
    }

    /**
     * What a mark draw type answers for a pipeline: its own in the ordinary passes, none for a stage.
     * {@code glint}: the item is drawn with the enchantment glint, which only the last step has to know.
     */
    record Provider(RenderPipeline pipeline, boolean glint) implements Function<OitStage, RenderPipeline> {
        Provider(RenderPipeline pipeline) { this(pipeline, false); }

        @Override public RenderPipeline apply(OitStage stage) { return stage == null ? pipeline : null; }
    }

    /** The pipeline for the last step if the draw type is a mark's, otherwise null. */
    public static RenderPipeline variant(Function<OitStage, RenderPipeline> provider) {
        if (!(provider instanceof Provider mark)) return null;
        if (mark.pipeline() instanceof BloomItemPipeline item) return item.seeThrough(mark.glint());
        return mark.pipeline() instanceof BloomCreaturePipeline creature ? creature.seeThrough() : mark.pipeline();
    }

    /** Called in every stage for a draw that belongs into the last step. The first stage keeps it. */
    public static void later(OitStage stage, Consumer<RenderPass> draw) {
        keep(LATER, stage, draw);
    }

    private static void keep(List<Consumer<RenderPass>> marks, OitStage stage, Consumer<RenderPass> draw) {
        if (stage == OitStage.DEPTH_BOUNDS && !failure && BloomPass.marking()) marks.add(draw);
    }

    /**
     * The defines a mark shader needs in the last step: the game's own numbers for that step, the define that makes
     * its include offer the depth functions, and this mod's switch.
     */
    static ShaderDefines defines(ShaderDefines own) {
        return own.withOverrides(RenderPipelines.OIT_COMPOSITE.getShaderDefines())
                .withOverrides(ShaderDefines.builder().define("OIT_ACCUMULATE").define("PT_BLOOM_OIT").build());
    }

    // ---- The last step

    /**
     * In place of the game's one draw of the last step, whose pipeline is already set. An error in it goes on to the
     * caller at once, with nothing more drawn into that pass, and the marks that waited are dropped either way.
     */
    public static void composite(RenderPass pass, Runnable draw) {
        if (LATER.isEmpty() && PARTICLES.isEmpty()) {
            draw.run();
            return;
        }
        try {
            compositeWithMarks(pass, draw);
        } finally {
            clear();
        }
    }

    private static void compositeWithMarks(RenderPass pass, Runnable draw) {
        CompiledRenderPipeline first = null, last = null;
        try {
            if (colour == null) {
                colour = new BloomCompositePipeline(RenderPipelines.OIT_COMPOSITE, false);
                depth = new BloomCompositePipeline(RenderPipelines.OIT_COMPOSITE, true);
            }
            first = compiled(colour, pass);
            last = compiled(depth, pass);
        } catch (RuntimeException error) {
            failed(error);
        }
        if (first == null || last == null) {
            draw.run();
            return;
        }
        pass.setPipeline(first);
        draw.run();
        for (Consumer<RenderPass> mark : LATER) mark.accept(pass);
        for (Consumer<RenderPass> mark : PARTICLES) mark.accept(pass);
        pass.setPipeline(last);
        draw.run();
    }

    private static CompiledRenderPipeline compiled(RenderPipeline pipeline, RenderPass pass) {
        CompiledRenderPipeline ready = RenderSystem.getCompiledPipelineNullable(pipeline, pass.activeSubpass());
        if (ready == null) throw new IllegalStateException("The bloom's pipeline did not compile: " + pipeline.getLocation());
        return ready;
    }

    private static void failed(RuntimeException error) {
        if (!failure) LOG.error("Bloom with Improved Transparency: see-through things do not glow until the resources are loaded again", error);
        failure = true;
    }

    // ---- Particles

    /**
     * One group of particles in one stage. The draw itself is the game's, or AsyncParticles' where that mod draws
     * its own way inside it; both ask the glow layer for its pipeline. If the first stage did, the same draw runs
     * once more in the last step, and only the glow layer reaches the picture then ({@link MarkRenderPass}).
     */
    public static void particles(OitStage stage, RenderPass pass, BiConsumer<OitStage, RenderPass> draw) {
        if (drawsGlow(stage, pass, draw)) keep(PARTICLES, stage, last -> particlesAgain(last, draw));
    }

    /** The layer provider records glow during the draw. A nested group must leave its caller's result intact. */
    private static boolean drawsGlow(OitStage stage, RenderPass pass, BiConsumer<OitStage, RenderPass> draw) {
        boolean previous = glowAsked;
        glowAsked = false;
        try {
            draw.accept(stage, pass);
            return glowAsked;
        } finally {
            glowAsked = previous;
        }
    }

    private static void particlesAgain(RenderPass pass, BiConsumer<OitStage, RenderPass> draw) {
        if (!BloomParticles.on()) return;
        try {
            RenderPipeline marking = BloomParticlePipeline.seeThrough(BloomDark.test());
            if (marking == null) return;
            compiled(marking, pass);
            particleMarkPipeline = marking;
            draw.accept(OitStage.ACCUMULATE, new MarkRenderPass(pass));
        } catch (RuntimeException error) {
            // Nothing is left open: the pass given to the draw passes no debug group on.
            BloomParticles.failed(error);
        } finally {
            particleMarkPipeline = null;
            glowNext = false;
        }
    }

    /** The glow layer's pipeline in a stage: the game's, or the marking one while the particles are drawn again. */
    static RenderPipeline glowLayer(RenderPipeline base, OitStage stage) {
        if (particleMarkPipeline != null) {
            glowNext = true;
            return particleMarkPipeline;
        }
        if (stage == OitStage.DEPTH_BOUNDS && BloomParticles.on()) glowAsked = true;
        return base;
    }

    /** Whether the pipeline about to be compiled is the glow layer's. */
    static boolean glowNext() { return glowNext; }

    /** The same, once: at the moment the pipeline is set. */
    static boolean takeGlow() {
        boolean glow = glowNext;
        glowNext = false;
        return glow;
    }
}
