package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: glowing particles on Minecraft 1.21.1. Two groups, by the way the game draws them.
 *
 * <p><b>Solid ones</b> (drawn without blending: flames, lava sparks and portal particles, and explosions, which have
 * a kind of their own here). The drawn alpha goes straight into the picture. Listed kinds carry a tag from the
 * moment they are made, an alpha of 254/255 in place of 1, which the game's own shader draws the same; a variant
 * of the particle shader writes the mark for tagged pixels. The explosion's puffs carry it only for the first
 * half of their life ({@code BloomExplosionMixin}).</p>
 *
 * <p><b>See-through ones</b> (end rod, firework sparks, and on this version also the glow squid's, wax and electric
 * sparks). Their blending mixes the alpha with what is behind, so one draw cannot look the same and leave a mark.
 * They move to a kind of this mod while the bloom marks ({@link #GLOW}): light added to the picture, the mark
 * added where the alpha goes.</p>
 *
 * <p>The shader is exchanged right after the game has set a kind up, in the loop both the game and AsyncParticles
 * have in the same place; none of that mod's classes is touched.</p>
 */
public final class BloomParticles {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    /** The tag of a solid glowing particle: between 254 and 255 of 255, so that it is 254 however it is rounded. */
    public static final float TAG = 254.5f / 255f;
    /** Drawn as the game's see-through particles; the marking shader and the blend are set in {@link #begun}. */
    public static final ParticleRenderType GLOW = new ParticleRenderType() {
        @Override public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT.begin(tesselator, textures);
        }
        @Override public String toString() { return "PT_BLOOM_GLOW"; }
    };
    private static volatile boolean failure = false;
    /** Whether the frame drawn last was one the bloom marked. Written on the render thread, read anywhere. */
    private static volatile boolean marked = false;
    /** The glow kind's blend is set and has to be put back. Render thread only. */
    private static boolean blending = false;

    private BloomParticles() {}

    /** At a draw, on the render thread: this frame is marked, the switch is on and no particle shader has failed. */
    public static boolean on() { return !failure && BloomSettings.particles() && BloomPass.marking(); }

    /**
     * Away from the draw: when particles are made and sorted into kinds, which happens before the frame is drawn and,
     * with AsyncParticles, on other threads. So this goes by the last frame that was drawn. A particle sorted into
     * the glow kind in a frame that then is not marked is drawn as the game's see-through ones.
     */
    public static boolean expected() { return marked && !failure && BloomSettings.particles(); }

    /** New solid particles are tagged while the bloom is expected to mark. */
    public static boolean tagging() { return expected(); }

    /** Render thread, once per frame: whether the bloom marks this frame. */
    public static void frame(boolean marking) { marked = marking; }

    /** The game's list of kinds in the order they are drawn, with the glow kind after the see-through one. */
    public static List<ParticleRenderType> withGlow(List<ParticleRenderType> order) {
        List<ParticleRenderType> more = new ArrayList<>(order);
        int seeThrough = more.indexOf(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT);
        more.add(seeThrough < 0 ? more.size() : seeThrough + 1, GLOW);
        return List.copyOf(more);
    }

    /** The game has set this kind up: the marking shader takes the place of its own. */
    public static void begun(ParticleRenderType type) {
        boolean glow = type == GLOW;
        if (!on() || !glow && type != ParticleRenderType.PARTICLE_SHEET_OPAQUE && type != ParticleRenderType.PARTICLE_SHEET_LIT) return;
        try {
            boolean dark = BloomDark.test();
            List<String> defines = new ArrayList<>(List.of("PT_BLOOM_PARTICLE"));
            if (glow) defines.add("PT_BLOOM_PARTICLE_ADD");
            if (dark) defines.add("PT_BLOOM_DARK");
            ShaderInstance shader = BloomShaders.particle("bloom_particle" + (glow ? "_glow" : "") + (dark ? "_dark" : ""),
                    defines.toArray(String[]::new));
            RenderSystem.setShader(() -> shader);
            if (glow) {
                // colour added to the picture, and the mark added to the alpha that is there
                RenderSystem.blendFunc(SourceFactor.ONE, DestFactor.ONE);
                blending = true;
            }
        } catch (IOException | RuntimeException error) {
            failed(error);
        }
    }

    /** The game has drawn the kind that was set up last. */
    public static void drawn() {
        if (!blending) return;
        blending = false;
        RenderSystem.defaultBlendFunc();
    }

    /** The resources were loaded again: everything is tried again. */
    public static void reloaded() { failure = false; }

    public static void failed(Exception error) {
        if (!failure) LOG.error("Bloom particle shader failed; particles are drawn by the game's own", error);
        failure = true;
    }
}
