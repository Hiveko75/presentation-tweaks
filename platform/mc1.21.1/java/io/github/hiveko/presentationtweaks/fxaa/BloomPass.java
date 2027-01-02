package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.bloom.BloomShaders;
import io.github.hiveko.presentationtweaks.fire.FireCompat;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomPostEffectAccessor;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom on Minecraft 1.21.1. The same marks in the world picture's alpha, the same seven passes and the same shaders
 * as on the newer versions (extract, four blurs, the combine at quarter size into the extract's picture, the resolve
 * with FXAA), drawn with the game's own shader and OpenGL helpers, because this version has no post chain a mod can
 * hand its own pictures to. The resolve writes the second picture {@link FxaaPass} keeps, which is then copied back.
 *
 * <p>The world's depth: this version clears the main depth after the world, to draw the hand over everything. Right
 * before that it is copied ({@link #keepWorldDepth}), once per marked frame. When no hand is drawn nothing is
 * cleared and the main depth is still the world's.</p>
 *
 * <p>Render thread only, apart from {@link #meshTagging}.</p>
 */
public final class BloomPass {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    /** The names in the shaders, in the order {@link BloomValues} gives the values. */
    private static final String[] VALUES = {"BloomParams", "InvProjection0", "InvProjection1", "InvProjection2",
            "InvProjection3", "BloomMore"};

    private static boolean marking = false;
    private static boolean terrainFailure = false;
    private static boolean skyFailure = false;
    /**
     * Whether chunk meshes get their light quads tagged. Decided by lasting states alone (supported set-up, no
     * shader pack, Improved Transparency off, a high-precision world picture, no bloom pass or terrain shader that
     * failed) and written in one place, {@link #beginFrame}: meshes are built on other threads at any moment, so a
     * frame that draws without bloom (one with another post effect) must not leave chunks without tags until they
     * are rebuilt. When one of the lasting settings changes while a world is shown, the world is redrawn once.
     */
    private static volatile boolean meshTagging = false;
    private static Matrix4f projection = null;
    /** The copy of the world's depth, its size, and whether it is this frame's. */
    private static int depth = 0;
    private static int depthWidth, depthHeight;
    private static boolean depthKept = false;
    /** The hand's clearing of the depth was reached, so only a kept copy has the world's depth. */
    private static boolean depthCleared = false;

    private TextureTarget extract, near, wide, wider, widest;
    /** The main target whose colour format was asked last, and the answer. */
    private RenderTarget asked;
    private int format;
    /** Whether the world's picture was a high-precision one when a world was last drawn. */
    private boolean floatMain = true;
    /** This frame may carry marks, also when the marking stopped half-way through it. */
    private boolean active;
    private boolean failed;
    private boolean announced;
    private boolean transparencyLogged;

    public static boolean marking() { return marking; }
    public static boolean meshTagging() { return meshTagging && BloomSettings.strength() > 0f; }
    public static void terrainFailed(RuntimeException error) {
        marking = false;
        if (!terrainFailure) LOG.error("Bloom terrain shader failed; terrain is drawn without marks", error);
        terrainFailure = true;
    }
    /** The sun and moon shader could not be made: both are drawn by the game's own until a retry. */
    public static boolean skyFailure() { return skyFailure; }
    public static void skyFailed(Throwable error) {
        if (!skyFailure) LOG.error("Bloom sun and moon shader failed; the game's own is used", error);
        skyFailure = true;
    }

    /** The projection the world is drawn with; positions are worked out from the depth with it. */
    public static void worldProjection(Matrix4f used) {
        if (marking) projection = new Matrix4f(used);
    }

    /** Called right before the game clears the main depth for the hand. */
    public static void keepWorldDepth() {
        depthCleared = true;
        if (!marking) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (depth == 0 || depthWidth != main.width || depthHeight != main.height) {
            releaseDepth();
            depth = GlStateManager._genTexture();
            depthWidth = main.width;
            depthHeight = main.height;
            GlStateManager._bindTexture(depth);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
            // the kind of depth picture the game's own targets have
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, depthWidth, depthHeight, 0,
                    GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);
        } else {
            GlStateManager._bindTexture(depth);
        }
        // the main target is what is being drawn to here; naming it makes sure it is also what is read from
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, depthWidth, depthHeight);
        GlStateManager._bindTexture(0);
        depthKept = true;
    }

    /** A setting changed: everything that failed is tried again. */
    void retry() {
        failed = false;
        terrainFailure = false;
        skyFailure = false;
        announced = false;
    }

    /** The resources were loaded again: every shader is made anew from them. */
    void reloaded() {
        retry();
        BloomShaders.close();
        BloomItemGlow.reloaded();
        BloomCreatureGlow.reloaded();
        BloomParticles.reloaded();
    }

    /** Before anything of the frame is drawn. */
    void beginFrame() {
        finish();
        Minecraft mc = Minecraft.getInstance();
        boolean supported = BloomSettings.available() && !ShaderPacks.inUse();
        // Improved Transparency draws the world through other targets and its own compositing pass, which this mask
        // was not made for.
        boolean transparency = supported && Minecraft.useShaderTransparency();
        RenderTarget main = mc.getMainRenderTarget();
        // The world's picture: marks need its high-precision form (cbbg switched on). Only known while a world is
        // drawn; in between the last answer stands, so leaving a world and coming back rebuilds nothing.
        if (supported && mc.level != null) floatMain = highPrecision(main);
        boolean tagging = supported && !transparency && !failed && !terrainFailure && floatMain;
        if (tagging != meshTagging) {
            meshTagging = tagging;
            // Meshes built under the other policy are rebuilt once. Nothing to do without a world or with the
            // slider at Off, where no mesh is tagged either way.
            if (mc.level != null && BloomSettings.strength() > 0f) FireCompat.redrawWorld(mc);
        }
        if (transparency && !transparencyLogged) LOG.info("Bloom is off while Improved Transparency is on");
        transparencyLogged = transparency;
        if (!tagging || BloomSettings.strength() <= 0f || mc.level == null || !main.useDepth
                // the game's own effect for the view of a mob writes the main picture after the world
                || mc.gameRenderer.currentEffect() != null && ((BloomPostEffectAccessor) mc.gameRenderer).pt$effectActive()) {
            releaseTargets();
            return;
        }
        try {
            // No frame is marked before everything that takes the marks out again is there.
            prepare(main);
            extractShader();
            blurShader();
            combineShader();
            resolveShader();
            projection = null;
            depthKept = false;
            depthCleared = false;
            active = true;
            marking = true;
            if (!announced) {
                announced = true;
                LOG.info("Bloom active: world {}x{}, near buffer {}x{}; strength {}", main.width, main.height,
                        extract.width, extract.height, BloomSettings.strength());
            }
        } catch (IOException | RuntimeException error) {
            fail(error);
        }
    }

    /** Whether the frame may carry marks and so must not be shown before {@link #draw} or {@link #cleanUp}. */
    boolean active() { return active; }

    /**
     * After the world and the hand: the glow is made, and the finished picture, with FXAA if that is on, replaces the
     * main one. False if that did not work; the marks have then been taken out of the picture.
     */
    boolean draw(FxaaPass fxaa, int fxaaLevel) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        marking = false;
        try {
            if (projection == null) throw new IllegalStateException("No camera projection");
            if (depthCleared && (!depthKept || depthWidth != main.width || depthHeight != main.height)) {
                // The hand has replaced world depth. Discard just this frame if the copy no longer fits.
                finish();
                cleanUp(main);
                return false;
            }
            Matrix4f inverse = new Matrix4f(projection).invert();
            if (!inverse.isFinite()) throw new IllegalStateException("Invalid camera projection");
            float[] values = BloomValues.of(inverse, false, fxaaLevel);
            int worldDepth = depthCleared ? depth : main.getDepthTextureId();
            prepare(main);
            TextureTarget result = fxaa.picture(main);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.colorMask(true, true, true, true);

            ShaderInstance shader = extractShader();
            shader.setSampler("InSampler", main.getColorTextureId());
            shader.setSampler("DepthSampler", main.getDepthTextureId());
            shader.setSampler("WorldDepthSampler", worldDepth);
            run(shader, main, extract, values);

            blur(extract, near, 1.25f, values);
            blur(near, wide, 2.25f, values);
            blur(wide, wider, 2.25f, values);
            blur(wider, widest, 2.25f, values);

            shader = combineShader();
            shader.setSampler("NearSampler", near.getColorTextureId());
            shader.setSampler("WideSampler", wide.getColorTextureId());
            shader.setSampler("WiderSampler", wider.getColorTextureId());
            shader.setSampler("WidestSampler", widest.getColorTextureId());
            run(shader, near, extract, values);

            shader = resolveShader();
            shader.setSampler("InSampler", main.getColorTextureId());
            shader.setSampler("GlowSampler", extract.getColorTextureId());
            shader.setSampler("DepthSampler", main.getDepthTextureId());
            shader.setSampler("WorldDepthSampler", worldDepth);
            shader.safeGetUniform("SubpixelBlend").set(Fxaa.SUBPIXEL);
            shader.safeGetUniform("EdgeThreshold").set(Fxaa.edgeThreshold(fxaaLevel));
            shader.safeGetUniform("EdgeThresholdMin").set(Fxaa.minContrast(fxaaLevel));
            fxaa.sendHalo(shader);
            // the main picture is the first sampler of this shader, and the only one that is not already read smoothly
            GL33.glBindSampler(0, fxaa.smoothSampler());
            try {
                run(shader, main, result, values);
            } finally {
                GL33.glBindSampler(0, 0);
            }
            FxaaPass.copy(result, main);
            finish();
            return true;
        } catch (IOException | RuntimeException error) {
            fail(error);
            cleanUp(main);
            return false;
        } finally {
            RenderSystem.depthMask(true);
        }
    }

    private void blur(TextureTarget from, TextureTarget to, float radius, float[] values) throws IOException {
        ShaderInstance shader = blurShader();
        shader.setSampler("InSampler", from.getColorTextureId());
        shader.safeGetUniform("Radius").set(radius);
        run(shader, from, to, values);
    }

    private static void run(ShaderInstance shader, RenderTarget in, RenderTarget out, float[] values) {
        shader.safeGetUniform("InSize").set((float) in.width, (float) in.height);
        shader.safeGetUniform("OutSize").set((float) out.width, (float) out.height);
        for (int i = 0; i < VALUES.length; i++) {
            shader.safeGetUniform(VALUES[i]).set(values[4 * i], values[4 * i + 1], values[4 * i + 2], values[4 * i + 3]);
        }
        out.bindWrite(true);
        FxaaPass.fill(shader);
    }

    /**
     * The way out for a marked frame that is given no glow. The marks are in the alpha of the main picture and
     * nothing after this point reads that alpha, so it is set to opaque. No shader is needed, since one may be what
     * has just failed.
     */
    private static void cleanUp(RenderTarget main) {
        main.bindWrite(true);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0f, 0f, 0f, 1f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
    }

    private static ShaderInstance extractShader() throws IOException {
        return BloomShaders.screen("bloom_extract", List.of("InSampler", "DepthSampler", "WorldDepthSampler"),
                uniforms(Map.of("InSize", 2, "OutSize", 2), true));
    }

    private static ShaderInstance blurShader() throws IOException {
        return BloomShaders.screen("bloom_blur", List.of("InSampler"),
                withMore(Map.of("InSize", 2, "OutSize", 2, "Radius", 1)));
    }

    private static ShaderInstance combineShader() throws IOException {
        Map<String, Integer> uniforms = withMore(Map.of());
        uniforms.put("BloomParams", 4);
        return BloomShaders.screen("bloom_combine",
                List.of("NearSampler", "WideSampler", "WiderSampler", "WidestSampler"), uniforms);
    }

    private static ShaderInstance resolveShader() throws IOException {
        Map<String, Integer> uniforms = uniforms(Map.of("InSize", 2, "SubpixelBlend", 1, "EdgeThreshold", 1,
                "EdgeThresholdMin", 1), true);
        for (String value : FxaaPass.HALO) uniforms.put(value, 4);
        return BloomShaders.screen("bloom_fxaa",
                List.of("InSampler", "GlowSampler", "DepthSampler", "WorldDepthSampler"), uniforms);
    }

    private static Map<String, Integer> withMore(Map<String, Integer> own) { return uniforms(own, false); }

    private static Map<String, Integer> uniforms(Map<String, Integer> own, boolean all) {
        Map<String, Integer> uniforms = new LinkedHashMap<>(own);
        if (all) for (String value : VALUES) uniforms.put(value, 4);
        else uniforms.put("BloomMore", 4);
        return uniforms;
    }

    /** The colour format is asked once: a new one always comes with new textures of the main target. */
    private boolean highPrecision(RenderTarget main) {
        if (asked != main) {
            GlStateManager._bindTexture(main.getColorTextureId());
            format = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            GlStateManager._bindTexture(0);
            asked = main;
        }
        return format == GL30.GL_RGBA16F || format == GL30.GL_RGBA32F;
    }

    void beforeTargetDestroyed(RenderTarget target) {
        if (target == asked) asked = null;
    }

    /** Quarter size for the extract and the near glow, then half of the size before for each wider level. */
    private void prepare(RenderTarget main) {
        int x = part(main.width, 4), y = part(main.height, 4);
        if (extract != null && extract.width == x && extract.height == y) return;
        releaseColorTargets();
        extract = target(x, y);
        near = target(x, y);
        wide = target(part(main.width, 8), part(main.height, 8));
        wider = target(part(main.width, 16), part(main.height, 16));
        widest = target(part(main.width, 32), part(main.height, 32));
    }

    private static int part(int size, int divisor) {
        return Math.max(1, (size + divisor - 1) / divisor);
    }

    private static TextureTarget target(int width, int height) {
        TextureTarget made = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        made.setFilterMode(GL11.GL_LINEAR);
        GlStateManager._bindTexture(made.getColorTextureId());
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, height, 0, GL11.GL_RGBA,
                GL11.GL_FLOAT, null);
        GlStateManager._bindTexture(0);
        return made;
    }

    void finish() {
        marking = false;
        active = false;
    }

    private void fail(Exception error) {
        LOG.error("Bloom disabled until setting changes or resources reload; ordinary FXAA remains available", error);
        failed = true;
        finish();
        releaseTargets();
    }

    /** The game's renderer closes. */
    void close() {
        finish();
        releaseTargets();
        BloomCreatureGlow.released();
        BloomShaders.close();
    }

    private void releaseTargets() {
        releaseColorTargets();
        releaseDepth();
    }

    // Resizing the blur targets during draw must preserve the world depth just copied for this frame.
    private void releaseColorTargets() {
        if (extract != null) extract.destroyBuffers();
        if (near != null) near.destroyBuffers();
        if (wide != null) wide.destroyBuffers();
        if (wider != null) wider.destroyBuffers();
        if (widest != null) widest.destroyBuffers();
        extract = near = wide = wider = widest = null;
    }

    private static void releaseDepth() {
        depthKept = false;
        if (depth != 0) GlStateManager._deleteTexture(depth);
        depth = 0;
    }
}
