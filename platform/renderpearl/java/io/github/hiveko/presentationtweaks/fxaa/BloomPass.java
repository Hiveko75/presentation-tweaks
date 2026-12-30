package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import io.github.hiveko.presentationtweaks.bloom.BloomPreload;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainChecks;
import io.github.hiveko.presentationtweaks.fire.FireCompat;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.hiveko.presentationtweaks.fxaa.BloomChain.*;

/** Render-thread only. Uses CBBG's float alpha as an opt-in experimental mask. No full-size auxiliary target.
 * Seven passes: extract, four blurs, the combine at quarter size (into the extract's picture), the resolve.
 * The sharp scene is not changed on the terrain pass; the existing FXAA presentation target consumes the mask.
 */
public final class BloomPass {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    private static final GpuFormat GLOW_FORMAT = GpuFormat.RGBA16_FLOAT;
    private static boolean marking = false;
    private static boolean terrainFailure = false;
    private static boolean skyFailure = false;
    /**
     * Whether chunk meshes get their light quads tagged. Decided by lasting states alone (supported set-up, no
     * shader pack, Improved Transparency off, a high-precision world picture, no bloom pass or terrain shader that
     * failed) and written in one place, {@link #beginFrame}: meshes are built on other
     * threads at any moment, so a frame that draws without bloom (the first one after a start or a resource reload,
     * one with another post effect) must not leave chunks without tags until they are rebuilt. Tags nobody reads cost
     * nothing: Sodium's own shader masks the three bits out. When one of the lasting settings changes while a world
     * is shown, the world is redrawn once, so no mesh keeps the old policy (tags, and a torch face moved to the
     * cut-out layer).
     */
    private static volatile boolean meshTagging = false;
    /** The chain whose passes, value blocks and targets were checked; a reload makes a new one. */
    private PostChain checked;
    private static boolean transparencyLogged;
    private static GpuFormat format = null;
    /** Whether the world's picture was a high-precision one when a world was last drawn. */
    private static boolean floatMain = true;
    private PostChain chain;
    /** This mod's own one-pass chain for a marked frame whose bloom pass failed; fetched and checked before marking. */
    private PostChain cleanUp, checkedCleanUp;
    /** A chain did not load. The game keeps it as missing until the resources are loaded again, so no retry before. */
    private boolean unloadable;
    private boolean preloadMismatchLogged;
    private TextureTarget extract, near, wide, wider, widest;
    private boolean failed;
    private boolean announced;

    public static boolean marking() { return marking; }
    public static boolean meshTagging() { return meshTagging && BloomSettings.strength() > 0f; }
    public static GpuFormat format() { return format; }
    public static void terrainFailed(RuntimeException error) {
        marking = false;
        if (!terrainFailure) LOG.error("Bloom terrain pipeline failed; original Sodium pipeline restored", error);
        terrainFailure = true;
    }
    /** The sun and moon pipeline could not be made or compiled: both are drawn by the game's own until a retry. */
    public static boolean skyFailure() { return skyFailure; }
    public static void skyFailed(RuntimeException error) {
        if (!skyFailure) LOG.error("Bloom sun and moon pipeline failed; the game's own is used", error);
        skyFailure = true;
    }

    /** A setting changed: a pass that failed while drawing is tried again. A chain that did not load is not. */
    void retry() {
        if (unloadable) return;
        failed = false; terrainFailure = false; skyFailure = false; announced = false; checked = null; checkedCleanUp = null;
    }
    /** The resources were loaded again: the game has new chains, so everything is tried again. */
    void reloaded() {
        unloadable = false;
        preloadMismatchLogged = false;
        cleanUp = null;
        retry();
        io.github.hiveko.presentationtweaks.bloom.BloomItemGlow.reloaded();
        io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow.reloaded();
        io.github.hiveko.presentationtweaks.bloom.BloomParticles.reloaded();
    }
    PostChain cleanUpChain() { return cleanUp; }

    /** Use the shader manager's own chains. Do not retain, activate or mark either one as checked here. */
    boolean preload(Minecraft mc) {
        if (!RenderSystem.isOnRenderThread() || failed || !BloomSettings.available()
                || BloomSettings.strength() <= 0f || ShaderPacks.inUse()) return false;
        if (mc.options != null && mc.options.improvedTransparency().get()) return false;
        PostChain glow = mc.getShaderManager().getPostChain(CHAIN_ID, TARGETS);
        PostChain fallback = mc.getShaderManager().getPostChain(CLEAN_UP, CLEAN_UP_TARGETS);
        if (glow == null || fallback == null) return false;
        if (GLOW_FORMAT == GpuFormat.RGBA16_FLOAT && BloomTerrainChecks.allowed(mc)
                && PreloadOptions.allowed("fxaaPreload")) {
            List<PostPass> passes;
            try {
                BloomChain.checkCleanUp(fallback);
                passes = BloomChain.checkPasses(glow);
            } catch (IllegalStateException mismatch) {
                if (!preloadMismatchLogged) {
                    LOG.warn("Skipping bloom preload for an incompatible post chain. {}", mismatch.getMessage());
                    preloadMismatchLogged = true;
                }
                return false;
            }
            // The final resolve and the cleanup write eight bits and are ready after getPostChain.
            int ready = BloomPreload.post(mc, passes.subList(0, 6));
            LOG.info("Bloom float post pipelines ready={}/6", ready);
        }
        return true;
    }

    boolean active() { return chain != null; }
    PostChain chain() { return chain; }

    /** After FXAA has returned the main target's own texture, before any terrain draw. */
    void beginFrame() {
        marking = false;
        chain = null;
        var mc = Minecraft.getInstance();
        boolean supported = BloomSettings.available() && !ShaderPacks.inUse();
        // Improved Transparency draws the world through other targets and its own compositing pass, which this mask
        // was not made for. Until that is worked out and tested, bloom stays off with it.
        boolean transparency = supported && mc.options != null && (mc.options.improvedTransparency().get()
                || (mc.gameRenderer != null && mc.gameRenderer.useImprovedTransparency()));
        // The world's picture: marks need its high-precision form (cbbg switched on). Only known while a world is
        // drawn; in between the last answer stands, so leaving a world and coming back rebuilds nothing.
        if (supported && mc.level != null && mc.gameRenderer != null) {
            var target = FxaaGame.mainTarget(mc.gameRenderer);
            if (target != null && target.getColorTexture() != null) {
                GpuFormat now = target.getColorTexture().getFormat();
                floatMain = now == GpuFormat.RGBA16_FLOAT || now == GpuFormat.RGBA32_FLOAT;
            }
        }
        boolean tagging = supported && !transparency && !failed && !terrainFailure && floatMain;
        if (tagging != meshTagging) {
            meshTagging = tagging;
            // Meshes built under the other policy are rebuilt once. Nothing to do without a world or with the
            // slider at Off, where no mesh is tagged either way.
            if (mc.level != null && BloomSettings.strength() > 0f) FireCompat.redrawWorld(mc);
        }
        if (transparency) {
            if (!transparencyLogged) {
                transparencyLogged = true;
                LOG.info("Bloom is off while Improved Transparency is on");
            }
            releaseTargets();
            return;
        }
        transparencyLogged = false;
        if (!supported || failed || terrainFailure || BloomSettings.strength() <= 0f) {
            releaseTargets();
            return;
        }
        if (mc.level == null || mc.gameRenderer == null) { releaseTargets(); return; }
        if (!mc.gameRenderer.gameRenderState().requestedPostEffects.isEmpty()) { releaseTargets(); return; }
        var main = FxaaGame.mainTarget(mc.gameRenderer);
        if (!main.hasDepth() || main.getColorTexture() == null) { releaseTargets(); return; }
        format = main.getColorTexture().getFormat();
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) { releaseTargets(); return; }
        try {
            chain = mc.getShaderManager().getPostChain(CHAIN_ID, TARGETS);
            if (chain == null) {
                unloadable = true;
                throw new IllegalStateException("Missing bloom post chain");
            }
            // No frame is marked without its way out: the clean-up chain must be there and be the one-pass chain
            // this code expects before the terrain writes a single mark.
            cleanUp = mc.getShaderManager().getPostChain(CLEAN_UP, CLEAN_UP_TARGETS);
            if (cleanUp == null) {
                unloadable = true;
                throw new IllegalStateException("Missing bloom clean-up post chain");
            }
            prepare(main);
            if (chain != checked) {
                check(chain, main);
                checked = chain;
            }
            if (cleanUp != checkedCleanUp) {
                BloomChain.checkCleanUp(cleanUp);
                checkedCleanUp = cleanUp;
            }
            marking = true;
            if (!announced) {
                announced = true;
                LOG.info("Bloom active: {}, world {}x{}, near buffer {}x{}; strength {}",
                        format, main.width, main.height, extract.width, extract.height, BloomSettings.strength());
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    /**
     * Before the first frame is marked for a chain: it must be the chain this code was written for, so that a marked
     * frame is always resolved. Seven passes; the extract, the combine and the resolve each have the value block, at
     * its full size; and the passes, laid out as they will run, write the five glow pictures and the result and leave
     * the main picture alone. The layout is only built, never run. A resource pack that replaces bloom_fxaa.json with
     * something else fails here, before any mark is written.
     */
    private void check(PostChain chain, RenderTarget main) {
        BloomChain.checkPasses(chain);
        FrameGraphBuilder frame = new FrameGraphBuilder();
        Map<Identifier, ResourceHandle<RenderTarget>> handles = new HashMap<>();
        PostChain.TargetBundle bundle = new PostChain.TargetBundle() {
            @Override public void replace(Identifier id, ResourceHandle<RenderTarget> handle) { handles.put(id, handle); }
            @Override public ResourceHandle<RenderTarget> get(Identifier id) { return handles.get(id); }
        };
        Map<Identifier, ResourceHandle<RenderTarget>> before = new HashMap<>();
        before.put(PostChain.MAIN_TARGET_ID, frame.importExternal("main", main));
        // the result picture belongs to FxaaPostEffect; for a layout that is never run any picture stands in for it
        before.put(RESULT, frame.importExternal("result", extract));
        before.put(EXTRACT_ID, frame.importExternal("bloom extract", extract));
        before.put(NEAR_ID, frame.importExternal("bloom near", near));
        before.put(WIDE_ID, frame.importExternal("bloom wide", wide));
        before.put(WIDER_ID, frame.importExternal("bloom wider", wider));
        before.put(WIDEST_ID, frame.importExternal("bloom widest", widest));
        handles.putAll(before);
        chain.addToFrame(frame, main.width, main.height, bundle);
        BloomChain.checkWrites(before, handles);
    }

    /** Quarter size for the extract and the near glow, then half of the size before for each wider level. */
    void prepare(RenderTarget main) {
        int x = part(main.width, 4), y = part(main.height, 4);
        if (extract == null || extract.width != x || extract.height != y) {
            releaseTargets();
            extract = new TextureTarget("PT Bloom extract", x, y, GLOW_FORMAT, null);
            near = new TextureTarget("PT Bloom near", x, y, GLOW_FORMAT, null);
            wide = new TextureTarget("PT Bloom wide", part(main.width, 8), part(main.height, 8), GLOW_FORMAT, null);
            wider = new TextureTarget("PT Bloom wider", part(main.width, 16), part(main.height, 16), GLOW_FORMAT, null);
            widest = new TextureTarget("PT Bloom widest", part(main.width, 32), part(main.height, 32), GLOW_FORMAT, null);
        }
    }

    private static int part(int size, int divisor) {
        return Math.max(1, (size + divisor - 1) / divisor);
    }

    void importTargets(FrameGraphBuilder frame, PostChain.TargetBundle bundle) {
        if (!active()) return;
        bundle.replace(EXTRACT_ID, frame.importExternal("bloom extract", extract));
        bundle.replace(NEAR_ID, frame.importExternal("bloom near", near));
        bundle.replace(WIDE_ID, frame.importExternal("bloom wide", wide));
        bundle.replace(WIDER_ID, frame.importExternal("bloom wider", wider));
        bundle.replace(WIDEST_ID, frame.importExternal("bloom widest", widest));
    }

    /** Inverse CAMERA projection for depth reconstruction. Supports both device clip-depth conventions. */
    void configure(GameRenderer renderer, int fxaaLevel) {
        var camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
        if (camera == null || camera.projectionMatrix == null) throw new IllegalStateException("No camera projection");
        Matrix4f inv = new Matrix4f(camera.projectionMatrix).invert();
        if (!inv.isFinite()) throw new IllegalStateException("Invalid camera projection");
        float[] values = BloomValues.of(inv, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne(), fxaaLevel);
        for (var pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            FxaaUniforms.write((PostPassAccessor) pass, "BloomConfig", values);
        }
    }

    void finish() { marking = false; chain = null; }
    void fail(RuntimeException error) {
        LOG.error("Bloom disabled until setting changes or resources reload; ordinary FXAA remains available", error);
        failed = true;
        finish();
        releaseTargets();
    }
    void release() {
        finish();
        releaseTargets();
        io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow.released();
    }
    private void releaseTargets() {
        if (extract != null) extract.destroyBuffers();
        if (near != null) near.destroyBuffers();
        if (wide != null) wide.destroyBuffers();
        if (wider != null) wider.destroyBuffers();
        if (widest != null) widest.destroyBuffers();
        extract = near = wide = wider = widest = null;
    }
}
