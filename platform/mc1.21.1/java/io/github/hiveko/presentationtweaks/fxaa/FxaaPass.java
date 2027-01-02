package io.github.hiveko.presentationtweaks.fxaa;

import java.io.IOException;
import java.util.List;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FXAA on the finished scene in Minecraft 1.21.1, drawn with the game's own shader and OpenGL helpers.
 * <p>
 * FXAA reads the main picture and writes a second picture of the same size and the same colour format; that one is
 * then copied back onto the main picture. The game's framebuffers here tie their colour and depth textures together,
 * so the trade of textures the newer versions use, which saves the copy, is not done.
 * <p>
 * Because the format is the same, nothing is rounded: with cbbg the main picture keeps its colour depth, the HUD
 * and its vignette are drawn onto that, and cbbg rounds the finished frame itself. That is why this version needs
 * neither the noise nor the vignette step of the newer ones. Without cbbg both pictures have the game's 8 bits.
 */
final class FxaaPass {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    /** In the game's own folder, because this version only looks for such shaders there. */
    private static final String SHADER_NAME = "presentation_tweaks_fxaa";

    /** The halo's names in the shaders, in the order {@link SkyHalo} gives the values. */
    static final List<String> HALO = List.of("HaloRay", "HaloRayAcross", "HaloRayUp", "HaloSun", "HaloSunLight",
            "HaloMoon", "HaloMoonLight");

    private ShaderInstance shader;
    private TextureTarget picture;
    /** The main target the second picture was made for. */
    private RenderTarget madeFor;
    private int smoothSampler;
    private boolean disabledAfterFailure;
    private boolean announced;
    /** This frame's sun and moon halo, empty for none. */
    private float[] haloValues = {};

    void useHalo(float[] values) { haloValues = values; }

    /** Hands this frame's halo to a shader that adds it; without one the shader is told so. */
    void sendHalo(ShaderInstance shader) {
        if (haloValues.length == 0) {
            shader.safeGetUniform(HALO.getFirst()).set(0F, 0F, 0F, 0F);
            return;
        }
        for (int i = 0; i < HALO.size(); i++) {
            shader.safeGetUniform(HALO.get(i)).set(haloValues[4 * i], haloValues[4 * i + 1],
                    haloValues[4 * i + 2], haloValues[4 * i + 3]);
        }
    }

    void draw(int level) {
        if (disabledAfterFailure) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        try {
            ShaderInstance fxaa = shader();
            TextureTarget result = picture(main);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.colorMask(true, true, true, true);
            result.bindWrite(true);
            fxaa.setSampler("InSampler", main.getColorTextureId());
            fxaa.safeGetUniform("InSize").set((float) main.width, (float) main.height);
            fxaa.safeGetUniform("SubpixelBlend").set(Fxaa.SUBPIXEL);
            fxaa.safeGetUniform("EdgeThreshold").set(Fxaa.edgeThreshold(level));
            fxaa.safeGetUniform("EdgeThresholdMin").set(Fxaa.minContrast(level));
            sendHalo(fxaa);
            // The game reads its main picture pixel by pixel; FXAA needs it smoothly. A sampler object does that for
            // this one draw without touching the texture's own settings.
            GL33.glBindSampler(0, smoothSampler());
            try {
                fill(fxaa);
            } finally {
                GL33.glBindSampler(0, 0);
            }
            copy(result, main);
            if (!announced) {
                announced = true;
                LOGGER.info("FXAA runs on the finished world picture");
            }
        } catch (IOException | RuntimeException exception) {
            disabledAfterFailure = true;
            close();
            LOGGER.error("FXAA switched off after a rendering failure; it is tried again when the setting"
                    + " changes or the resources are loaded again", exception);
        } finally {
            // As the game's own post effects leave it; the game binds the main target itself right after this.
            RenderSystem.depthMask(true);
        }
    }

    /** Draws the bound picture full with this shader. */
    static void fill(ShaderInstance shader) {
        shader.apply();
        BufferBuilder corners = RenderSystem.renderThreadTesselator()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        corners.addVertex(0.0F, 0.0F, 0.0F);
        corners.addVertex(1.0F, 0.0F, 0.0F);
        corners.addVertex(1.0F, 1.0F, 0.0F);
        corners.addVertex(0.0F, 1.0F, 0.0F);
        BufferUploader.draw(corners.buildOrThrow());
        shader.clear();
    }

    /** Copies the finished picture onto the main one; both have the same size and format. */
    static void copy(RenderTarget result, RenderTarget main) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, result.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    void retry() {
        disabledAfterFailure = false;
        closeShader();
    }

    void beforeTargetDestroyed(RenderTarget target) {
        if (target == madeFor) releasePicture();
    }

    void releasePicture() {
        madeFor = null;
        if (picture != null) {
            TextureTarget old = picture;
            picture = null;
            old.destroyBuffers();
        }
    }

    void close() {
        releasePicture();
        closeShader();
        if (smoothSampler != 0) {
            GL33.glDeleteSamplers(smoothSampler);
            smoothSampler = 0;
        }
    }

    private void closeShader() {
        if (shader != null) {
            shader.close();
            shader = null;
        }
    }

    private ShaderInstance shader() throws IOException {
        if (shader == null) {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), SHADER_NAME,
                    DefaultVertexFormat.POSITION);
        }
        return shader;
    }

    int smoothSampler() {
        if (smoothSampler == 0) {
            smoothSampler = GL33.glGenSamplers();
            GL33.glSamplerParameteri(smoothSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL33.glSamplerParameteri(smoothSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL33.glSamplerParameteri(smoothSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL33.glSamplerParameteri(smoothSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        return smoothSampler;
    }

    /**
     * The second picture, with the main picture's size and colour format. The format is asked only when the picture
     * is made: a new format (cbbg switched on or off) always comes with new textures of the main target.
     */
    TextureTarget picture(RenderTarget main) {
        if (picture != null && madeFor == main && picture.width == main.width && picture.height == main.height) {
            return picture;
        }
        releasePicture();
        TextureTarget made = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        GlStateManager._bindTexture(main.getColorTextureId());
        int format = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
        if (format != GL11.GL_RGBA8 && format != GL11.GL_RGBA) {
            GlStateManager._bindTexture(made.getColorTextureId());
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, format, main.width, main.height, 0, GL11.GL_RGBA,
                    GL11.GL_UNSIGNED_BYTE, null);
        }
        GlStateManager._bindTexture(0);
        picture = made;
        madeFor = main;
        return made;
    }
}
