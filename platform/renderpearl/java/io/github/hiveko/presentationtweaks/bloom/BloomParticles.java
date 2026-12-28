package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: glowing particles. Two groups, by the layer the game draws them in.
 *
 * <p><b>Solid ones</b> (the game's OPAQUE layer: flames, lava sparks, glow and portal particles). That layer does
 * not blend, so the drawn alpha goes straight into the picture, like the terrain's. Listed kinds carry a tag from
 * the moment they are made, an alpha of 254/255 in place of 1, which the game's own shader draws the same. A
 * variant of the layer's pipeline switches on code in {@code core/particle} that writes the mark for tagged
 * pixels. Nothing is done per frame for a particle.</p>
 *
 * <p>The explosion's puffs are solid too and carry the same tag, but only for the first half of their life, while
 * a resource pack can show them as a fireball ({@code BloomExplosionMixin}).</p>
 *
 * <p><b>See-through ones</b> (fireflies, end rod, firework sparks; the TRANSLUCENT layer). Their blending mixes
 * the alpha with what is behind, so one draw cannot look the same and leave a mark. They move to a layer of this
 * mod while the bloom marks: light added to the picture, the mark added where the alpha goes.</p>
 *
 * <p>The pipeline is handed out where the game hands out a layer's pipeline, and AsyncParticles asks there for
 * every draw in both of its ways; none of its classes is touched and nothing runs on its threads.</p>
 */
public final class BloomParticles {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    /** The tag of a solid glowing particle: between 254 and 255 of 255, so that it is 254 however it is rounded. */
    public static final float TAG = 254.5f / 255f;
    /** The see-through kinds that move to the glow layer. By name: one of the classes is not public. */
    private static final Set<String> GLOW_KINDS = Set.of(
            "net.minecraft.client.particle.FireflyParticle",
            "net.minecraft.client.particle.EndRodParticle",
            "net.minecraft.client.particle.FireworkParticles$SparkParticle");
    private static final ClassValue<Boolean> GLOW_KIND = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            return GLOW_KINDS.contains(type.getName());
        }
    };
    private static volatile boolean failure;
    /** Whether the frame drawn last was one the bloom marked. Written on the render thread, read anywhere. */
    private static volatile boolean marked;
    /** Whether the code was added to both stages of the game's particle shader when it was last loaded. */
    private static volatile boolean vertexPatched, fragmentPatched;

    private BloomParticles() {}

    /**
     * At a draw, on the render thread: this frame is marked, the switch is on, the shader carries the bloom's code
     * and no particle pipeline has failed since the resources were loaded.
     */
    public static boolean on() {
        return !failure && vertexPatched && fragmentPatched && BloomSettings.particles() && BloomPass.marking();
    }

    /**
     * Away from the draw: when particles are made, and when the game sorts them into layers, which happens before
     * the frame is drawn and, with AsyncParticles, on other threads. The frame's own flag is not set yet at that
     * point, so this goes by the last frame that was drawn. A particle sorted into the glow layer in a frame that
     * then is not marked is drawn with the game's own pipeline.
     */
    public static boolean expected() {
        return marked && !failure && vertexPatched && fragmentPatched && BloomSettings.particles();
    }

    /** New solid particles are tagged while the bloom is expected to mark. */
    public static boolean tagging() { return expected(); }

    /** Render thread, once per frame: whether the bloom marks this frame. */
    public static void frame(boolean marking) { marked = marking; }

    /** A stage of the particle shader was read: whether the bloom's code could be added to it. */
    public static void patched(boolean vertex, boolean applied) {
        if (vertex) vertexPatched = applied; else fragmentPatched = applied;
    }

    public static boolean glowKind(Object particle) { return GLOW_KIND.get(particle.getClass()); }

    /** The resources were loaded again (not: a shader source was read): everything is tried again. */
    public static void reloaded() {
        failure = false;
        BloomParticlePipeline.reloaded();
    }

    public static void failed(RuntimeException error) {
        if (!failure) LOG.error("Bloom particle pipeline failed; particles are drawn by the game's own", error);
        failure = true;
    }
}
