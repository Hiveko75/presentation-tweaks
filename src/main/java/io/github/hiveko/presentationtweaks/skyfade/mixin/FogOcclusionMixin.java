package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Leave Sodium's option untouched, including when its settings screen saves the options during a fade. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class FogOcclusionMixin {
    // getSearchDistance takes no arguments on 1.21.1 and FogParameters on later versions.
    // Sodium 0.6 (1.21.1) has the option in SodiumGameOptions, later versions in SodiumOptions; the one not there is skipped.
    @ModifyExpressionValue(method = "getSearchDistance", require = 0, remap = false,
            at = {
                @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/gui/SodiumOptions$PerformanceSettings;useFogOcclusion:Z"),
                @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/gui/SodiumGameOptions$PerformanceSettings;useFogOcclusion:Z")
            })
    private boolean skyFade$useFogOcclusion(boolean enabled) {
        return enabled && !SkyFade.suppressFogOcclusion();
    }
}
