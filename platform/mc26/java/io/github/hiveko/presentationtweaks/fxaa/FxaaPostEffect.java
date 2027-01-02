package io.github.hiveko.presentationtweaks.fxaa;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.resource.ResourceHandle;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FXAA on the finished scene through Minecraft's own post chain (1.21.11 to 26.4). The post chain is part of the game's
 * renderer and runs on OpenGL and on Vulkan alike, so nothing here depends on the graphics API.
 * <p>
 * One pass: FXAA reads the main picture and writes its result, rounded to 8 bits with a small noise, into a target
 * of its own ({@link ResolvedScene}). That result then stands in for the main picture until the next world frame,
 * so there is no copy back and everything drawn afterwards (HUD, menus, blur) is drawn onto the 8-bit result. The
 * main render target stays the same object and keeps its depth.
 * <p>
 * With a main picture that has more colour depth than 8 bits (cbbg), the rounding with noise is the step down to 8
 * bits. With the game's own 8-bit main picture the same pass runs and the rounding only touches the pixels FXAA
 * changed. Nothing here asks which of the two it is.
 * <p>
 * The game's vignette is applied in the same pass, before the rounding ({@link FxaaVignette}): the game draws it
 * as part of the HUD, and on the rounded result it would be rounded a second time, without noise.
 * <p>
 * The sun and moon halo ({@link SkyHalo}) is added in the same pass too. With anti-aliasing and bloom off the pass
 * runs for the halo alone, and smooths nothing.
 * <p>
 * Moved here from Hiveko's OpenGL build of Salt's Anti Aliasing (branch mc26.4, 1.1+opengl.5), where this class
 * was written.
 */
final class FxaaPostEffect {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    private static final Identifier FXAA_EFFECT = Identifier.parse("presentation-tweaks:fxaa");
    /** The output target named in fxaa.json; it is handed to the post chain as an external target. */
    private static final Identifier RESULT_TARGET = Identifier.parse("presentation-tweaks:fxaa_result");
    private static final Set<Identifier> CHAIN_TARGETS = Set.of(PostChain.MAIN_TARGET_ID, RESULT_TARGET);

    private final CrossFrameResourcePool resourcePool = new CrossFrameResourcePool(3);
    private final ResolvedScene result = new ResolvedScene();
    private final BloomPass bloom = new BloomPass();
    private final FxaaVignette vignette = new FxaaVignette();
    private boolean disabledAfterFailure;
    private boolean announced;
    private boolean warnedAboutReplacedEffect;
    private boolean warnedAboutMarks;
    /** This frame's sun and moon halo, empty for none. */
    private float[] halo = {};
    /** The ordinary chain did not load; the game keeps it as missing until the resources are loaded again. */
    private boolean unloadable;

    /** A setting changed: a pass that failed while drawing is tried again. A chain that did not load is not. */
    void retry() {
        if (!unloadable) disabledAfterFailure = false;
        warnedAboutReplacedEffect = false;
        bloom.retry();
    }

    /** The resources were loaded again: the game has new chains, so everything is tried again. */
    void reloaded() {
        unloadable = false;
        warnedAboutMarks = false;
        bloom.reloaded();
        retry();
    }

    boolean bloomActive() { return bloom.active(); }

    void releaseResources() {
        bloom.release();
        result.close();
        resourcePool.clear();
    }

    /** Before the world is drawn: the main target gets its own colour texture back. */
    void beginFrame() {
        result.restore();
        vignette.beginFrame();
        // Always: bloom has its own failure state, and its mesh policy must follow every frame, also while the
        // ordinary FXAA pass is off after a failure of its own.
        bloom.beginFrame();
    }

    /** Fetch the actual chains again after a reload. Minecraft owns their lifetime. */
    void preload(Minecraft minecraft) {
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        try {
            if (!disabledAfterFailure && PreloadOptions.allowed("fxaaPreload")
                    && (Fxaa.levelToDraw() != Fxaa.OFF || SkyHalo.wanted())) {
                long start = System.nanoTime();
                if (minecraft.getShaderManager().getPostChain(FXAA_EFFECT, CHAIN_TARGETS) != null)
                    LOGGER.info("FXAA chain prepared in {} ms", (System.nanoTime() - start) / 1_000_000);
            }
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.warn("Skipping optional FXAA preload", failure);
        }
        preloadBloom(minecraft);
    }

    /** Also used when the slider leaves Off in an open world. A plain FXAA failure is independent. */
    void preloadBloom(Minecraft minecraft) {
        try {
            long start = System.nanoTime();
            if (bloom.preload(minecraft))
                LOGGER.info("Bloom chains prepared in {} ms", (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.warn("Skipping optional bloom preload", failure);
        }
    }

    RenderTarget colorOwner(RenderTarget main) {
        return result.colorOwner(main);
    }

    boolean resultShown() {
        return result.shown();
    }

    boolean tookVignette(Object element) {
        return vignette.took(element);
    }

    void beforeTargetDestroyed(RenderTarget target) {
        result.beforeDestroy(target);
    }

    void apply(GameRenderer gameRenderer, int level) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            // No world: the result picture is not needed until the next one is entered.
            result.close();
            bloom.release();
            return;
        }
        if (!FxaaGame.worldDrawn(gameRenderer)) {
            // A world exists but this frame does not draw it (loading); there is no scene to smooth.
            bloom.finish();
            return;
        }
        halo = SkyHalo.frame(FxaaGame.haloSky(gameRenderer), minecraft);
        if (bloom.active()) {
            // This frame was marked for bloom, and its bloom pass resolves it. Should that fail, the mod's own
            // clean-up chain takes the frame; it was fetched and checked before the frame was marked. It does not
            // smooth: it puts the alpha of the marked pixels right and rounds the picture. The ordinary FXAA chain
            // is not used for this, because a resource pack may replace it.
            PostChain cleanUp = bloom.cleanUpChain();
            if (pass(gameRenderer, minecraft, level, Kind.BLOOM, bloom.chain())) return;
            if (!pass(gameRenderer, minecraft, level, Kind.CLEAN_UP, cleanUp) && !warnedAboutMarks) {
                warnedAboutMarks = true;
                LOGGER.warn("A frame marked for bloom could not be cleaned up after its bloom pass failed");
            }
            return;
        }
        if ((level != Fxaa.OFF || halo.length > 0) && !disabledAfterFailure) pass(gameRenderer, minecraft, level, Kind.ORDINARY, null);
    }

    private enum Kind { ORDINARY, BLOOM, CLEAN_UP }

    /**
     * One try with one chain. For the ordinary chain: true when it ran. For the bloom chain and the clean-up chain:
     * true only when their result is the picture now.
     */
    private boolean pass(GameRenderer gameRenderer, Minecraft minecraft, int level, Kind kind, PostChain given) {
        RenderTarget mainTarget = FxaaGame.mainTarget(gameRenderer);
        boolean drawn = false;
        boolean shown = false;
        try {
            PostChain postChain = given;
            if (kind == Kind.ORDINARY) {
                postChain = minecraft.getShaderManager().getPostChain(FXAA_EFFECT, CHAIN_TARGETS);
                if (postChain == null) {
                    unloadable = true;
                    throw new IllegalStateException("Shader unavailable: " + FXAA_EFFECT);
                }
                if (!announced) {
                    announced = true;
                    LOGGER.info("FXAA runs through the game's post chain");
                }
            } else if (postChain == null) {
                throw new IllegalStateException("No post chain for " + kind);
            }
            if (kind != Kind.CLEAN_UP) {
                FxaaUniforms.update(postChain, Fxaa.SUBPIXEL, Fxaa.edgeThreshold(level), Fxaa.minContrast(level));
                FxaaUniforms.halo(postChain, halo);
                if (kind == Kind.BLOOM) bloom.configure(gameRenderer, level);
                vignette.prepare(postChain, gameRenderer);
            }
            RenderTarget resultTarget = result.prepare(mainTarget);
            FrameGraphBuilder frame = new FrameGraphBuilder();
            Targets targets = new Targets();
            targets.replace(PostChain.MAIN_TARGET_ID, frame.importExternal("main", mainTarget));
            ResourceHandle<RenderTarget> resultBefore =
                    frame.importExternal("presentation-tweaks fxaa result", resultTarget);
            targets.replace(RESULT_TARGET, resultBefore);
            if (kind == Kind.BLOOM) bloom.importTargets(frame, targets);
            postChain.addToFrame(frame, mainTarget.width, mainTarget.height, targets);
            // A pass that writes a target gives it a new handle. The same handle means the post effect in use
            // does not write the result (a resource pack replaces fxaa.json): then the main picture is left as
            // that effect wrote it and nothing is traded. The mod's own two chains were checked before the frame
            // was marked; should one not write the result all the same, it is not run.
            boolean wroteResult = targets.get(RESULT_TARGET) != resultBefore;
            if (kind != Kind.ORDINARY && !wroteResult) throw new IllegalStateException(kind + " does not write " + RESULT_TARGET);
            if (!wroteResult) vignette.giveBack(postChain);
            frame.execute(resourcePool);
            drawn = true;
            if (wroteResult) {
                result.showOn(mainTarget);
                // asked, not assumed: showOn leaves quietly when it has no picture to show
                shown = result.shown();
                if (kind != Kind.ORDINARY && !shown) throw new IllegalStateException("The result of " + kind + " was not shown");
            } else if (!warnedAboutReplacedEffect) {
                warnedAboutReplacedEffect = true;
                LOGGER.warn("The FXAA post effect in use does not write {} (is fxaa.json replaced by a resource"
                        + " pack?); the main picture stays as that effect leaves it", RESULT_TARGET);
            }
        } catch (RuntimeException exception) {
            result.close();
            resourcePool.clear();
            switch (kind) {
                case BLOOM -> bloom.fail(exception);
                case CLEAN_UP -> LOGGER.error("The clean-up after a failed bloom pass failed", exception);
                case ORDINARY -> {
                    disabledAfterFailure = true;
                    LOGGER.error(unloadable
                            ? "FXAA switched off: its post chain did not load; it is tried again when the resources are loaded again"
                            : "FXAA switched off after a rendering failure; it is tried again when the setting changes"
                            + " or the resources are loaded again", exception);
                }
            }
        } finally {
            bloom.finish();
            // The vignette counts as drawn only when the pass that carries it was shown; otherwise the HUD draws it.
            // The clean-up pass carries none, and the failed bloom pass before it has already handed it back.
            if (kind != Kind.CLEAN_UP) vignette.finish(shown);
            resourcePool.endFrame();
        }
        return kind == Kind.ORDINARY ? drawn : shown;
    }

    /** The two targets the FXAA post chain uses: the main picture (read) and the FXAA result (written). */
    private static final class Targets implements PostChain.TargetBundle {
        private final Map<Identifier, ResourceHandle<RenderTarget>> handles = new HashMap<>();

        @Override
        public void replace(Identifier id, ResourceHandle<RenderTarget> handle) {
            handles.put(id, handle);
        }

        @Override
        public ResourceHandle<RenderTarget> get(Identifier id) {
            return handles.get(id);
        }
    }
}
