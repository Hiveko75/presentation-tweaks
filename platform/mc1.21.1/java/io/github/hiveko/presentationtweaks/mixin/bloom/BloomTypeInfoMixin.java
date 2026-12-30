package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.bloom.BloomTypeInfo;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Bloom: a draw type of the game says which texture it has and whether it leaves out back faces. */
@Mixin(targets = "net.minecraft.client.renderer.RenderType$CompositeRenderType")
public abstract class BloomTypeInfoMixin extends RenderType implements BloomTypeInfo {
    @Shadow @Final private RenderType.CompositeState state;

    protected BloomTypeInfoMixin(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling,
                                 boolean sorted, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sorted, setup, clear);
    }

    @Override
    public ResourceLocation presentationTweaks$texture() {
        for (RenderStateShard part : ((BloomTypeStatesAccessor) (Object) this.state).presentationTweaks$states()) {
            if (part instanceof BloomTypeTextureInvoker texture) return texture.presentationTweaks$cutoutTexture().orElse(null);
        }
        return null;
    }

    @Override
    public boolean presentationTweaks$culls() {
        for (RenderStateShard part : ((BloomTypeStatesAccessor) (Object) this.state).presentationTweaks$states()) {
            // the light map and the overlay are the other two on/off parts
            if (part instanceof BloomTypeSwitchAccessor cull && "cull".equals(((BloomTypeNameAccessor) part).presentationTweaks$name()))
                return cull.presentationTweaks$enabled();
        }
        return true;
    }
}
