package io.github.hiveko.presentationtweaks.fxaa;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.resource.ResourceHandle;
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

    void retry() {
        disabledAfterFailure = false;
        warnedAboutReplacedEffect = false;
        bloom.retry();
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
        if (!disabledAfterFailure) bloom.beginFrame();
    }

    /**
     * At the end of a resource load, before a world is shown: has the game build the post chains this effect is going
     * to use, so their shaders are compiled now and not in the first frame of the world. The same call the first
     * frame would make; the game keeps the chain. Moved here from Modpack Patches, which could only do it after
     * comparing checksums of this mod's classes and files.
     */
    void preload(Minecraft minecraft) {
        if (disabledAfterFailure || minecraft.level != null) return;
        try {
            long start = System.nanoTime();
            boolean smoothing = Fxaa.levelToDraw() != Fxaa.OFF
                    && minecraft.getShaderManager().getPostChain(FXAA_EFFECT, CHAIN_TARGETS) != null;
            boolean glow = bloom.preload(minecraft);
            if (smoothing || glow) LOGGER.info("Post chains prepared ahead in {} ms (FXAA: {}, bloom: {})",
                    (System.nanoTime() - start) / 1_000_000, smoothing, glow);
        } catch (RuntimeException exception) {
            LOGGER.warn("The post chains could not be prepared ahead; they are built when first used", exception);
        }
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
        if (disabledAfterFailure) { bloom.finish(); return; }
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
        // A frame that was marked for bloom and whose bloom pass fails is still smoothed by the ordinary pass, when
        // FXAA is on: the picture then goes through the 8-bit result like every other frame, and no mark outside
        // the ordinary alpha range is left in it. With FXAA off that one frame is shown as it is.
        boolean marked = bloom.active();
        if (marked && pass(gameRenderer, minecraft, level, true, false)) return;
        if (level != Fxaa.OFF) pass(gameRenderer, minecraft, level, false, false);
        // FXAA is off and the bloom pass of a marked frame failed: the ordinary chain runs once all the same, with
        // limits no edge reaches. It smooths nothing; it puts the alpha of the marked pixels right and rounds the
        // picture, so this frame leaves like every other one.
        else if (marked) pass(gameRenderer, minecraft, level, false, true);
    }

    /**
     * One try with the bloom chain or with the ordinary one. False when it failed. {@code roundOnly}: the ordinary
     * chain with limits that no edge reaches (see apply).
     */
    private boolean pass(GameRenderer gameRenderer, Minecraft minecraft, int level, boolean withBloom, boolean roundOnly) {
        RenderTarget mainTarget = FxaaGame.mainTarget(gameRenderer);
        boolean drawn = false;
        boolean shown = false;
        try {
            PostChain postChain = withBloom ? bloom.chain() : minecraft.getShaderManager().getPostChain(FXAA_EFFECT, CHAIN_TARGETS);
            if (postChain == null) {
                throw new IllegalStateException("Shader unavailable: " + FXAA_EFFECT);
            }
            if (!announced && !roundOnly) {
                announced = true;
                LOGGER.info("FXAA runs through the game's post chain");
            }
            if (roundOnly) FxaaUniforms.update(postChain, 0f, 1.0e9f, 1.0e9f);
            else FxaaUniforms.update(postChain, Fxaa.SUBPIXEL, Fxaa.edgeThreshold(level), Fxaa.minContrast(level));
            if (withBloom) bloom.configure(gameRenderer, level);
            vignette.prepare(postChain, gameRenderer);
            RenderTarget resultTarget = result.prepare(mainTarget);
            FrameGraphBuilder frame = new FrameGraphBuilder();
            Targets targets = new Targets();
            targets.replace(PostChain.MAIN_TARGET_ID, frame.importExternal("main", mainTarget));
            ResourceHandle<RenderTarget> resultBefore =
                    frame.importExternal("presentation-tweaks fxaa result", resultTarget);
            targets.replace(RESULT_TARGET, resultBefore);
            if (withBloom) bloom.importTargets(frame, targets);
            postChain.addToFrame(frame, mainTarget.width, mainTarget.height, targets);
            // A pass that writes a target gives it a new handle. The same handle means the post effect in use
            // does not write the result (a resource pack replaces fxaa.json): then the main picture is left as
            // that effect wrote it and nothing is traded.
            boolean wroteResult = targets.get(RESULT_TARGET) != resultBefore;
            // The bloom chain was checked before the frame was marked (BloomPass.check); should it not write the
            // result all the same, nothing is run and the frame is treated like any other failed bloom pass.
            if (withBloom && !wroteResult) throw new IllegalStateException("The bloom post chain does not write " + RESULT_TARGET);
            frame.execute(resourcePool);
            drawn = true;
            if (wroteResult) {
                result.showOn(mainTarget);
                // asked, not assumed: showOn leaves quietly when it has no picture to show
                shown = result.shown();
            } else if (!warnedAboutReplacedEffect) {
                warnedAboutReplacedEffect = true;
                LOGGER.warn("The FXAA post effect in use does not write {} (is fxaa.json replaced by a resource"
                        + " pack?); the main picture stays as that effect leaves it", RESULT_TARGET);
            }
        } catch (RuntimeException exception) {
            if (withBloom) bloom.fail(exception);
            else disabledAfterFailure = true;
            result.close();
            resourcePool.clear();
            if (!withBloom) LOGGER.error("FXAA switched off after a rendering failure; it is tried again when the setting"
                    + " changes or the resources are loaded again", exception);
        } finally {
            bloom.finish();
            // The vignette counts as drawn only when the pass that carries it was shown; otherwise the HUD draws it.
            vignette.finish(shown);
            resourcePool.endFrame();
        }
        // A bloom pass counts only when its result is the picture now; otherwise the ordinary pass takes the frame.
        return withBloom ? shown : drawn;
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
