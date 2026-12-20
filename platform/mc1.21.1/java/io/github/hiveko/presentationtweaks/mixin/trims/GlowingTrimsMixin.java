package io.github.hiveko.presentationtweaks.mixin.trims;

import io.github.hiveko.presentationtweaks.Tweaks;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Glowing armor trims (Minecraft 1.21 and 1.21.1): the trim layer of worn armor is drawn with the full light value,
 * so it stays bright in the dark. Players, mobs and armor stands alike, since all worn armor is drawn here.
 * <p>
 * This version draws a trim in a method of its own, {@code HumanoidArmorLayer.renderTrim}, with one call that
 * draws the armor model; that call's light value (argument 2) is replaced.
 * <p>
 * The idea is the Glowing Trims mod's (MinionDude19); the code is written anew. Left out while another glowing
 * trims mod is installed ({@code Overlaps}).
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class GlowingTrimsMixin {
    @ModifyArg(
            method = "renderTrim",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/HumanoidModel;renderToBuffer("
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
            index = 2)
    private int presentationTweaks$trimLight(int light) {
        return Tweaks.glowingTrims() ? Tweaks.FULL_BRIGHT : light;
    }
}
