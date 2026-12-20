package io.github.hiveko.presentationtweaks.mixin.trims;

import io.github.hiveko.presentationtweaks.Tweaks;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Glowing armor trims (Minecraft 26.4 and 26.4.1): the trim layer of worn armor is drawn with the full light value, so it
 * stays bright in the dark. Players, mobs and armor stands alike, since all worn armor is drawn here.
 * <p>
 * {@code renderLayers} draws the armor's own layers first and the trim after them. The trim is found by the call
 * that picks its render type ({@code RenderTypes.armorTrim}): the first {@code submitModel} after that call is the trim, and
 * its light value (argument 4) is replaced. Nothing is counted, so a call another mod adds before it does not
 * move the hook, and the glint drawn after the trim keeps its light.
 * <p>
 * The idea is the Glowing Trims mod's (MinionDude19); the code is written anew. Left out while another glowing
 * trims mod is installed ({@code Overlaps}).
 */
@Mixin(EquipmentLayerRenderer.class)
public abstract class GlowingTrimsMixin {
    @ModifyArg(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)I",
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorTrim("
                            + "Lnet/minecraft/resources/Identifier;"
                            + "Z)Lnet/minecraft/client/renderer/rendertype/RenderType;")),
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"),
            index = 4)
    private int presentationTweaks$trimLight(int light) {
        return Tweaks.glowingTrims() ? Tweaks.FULL_BRIGHT : light;
    }
}
