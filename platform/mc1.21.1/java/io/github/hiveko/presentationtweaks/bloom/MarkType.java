package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;

/**
 * A draw that writes only the bloom's mark, over a thing the game has already drawn. It is set up as the game's draw
 * type for cut-out mobs with the same texture (light map, overlay, back faces); then this mod's shader takes
 * over, only the picture's alpha is written, and the depth is tested and not written.
 */
final class MarkType extends RenderType {
    interface Shader { ShaderInstance get() throws IOException; }

    private final Shader shader;
    /** Whether a failure of this draw is the mob glow's or the item glow's. */
    final boolean creature;

    MarkType(String name, RenderType base, Shader shader, boolean creature) {
        super(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, () -> {
            base.setupRenderState();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.colorMask(false, false, false, true);
        }, () -> {
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            base.clearRenderState();
        });
        this.shader = shader;
        this.creature = creature;
    }

    /** Throws if the shader cannot be made; then nothing of the draw has been set up. */
    ShaderInstance shader() {
        try {
            return shader.get();
        } catch (IOException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
