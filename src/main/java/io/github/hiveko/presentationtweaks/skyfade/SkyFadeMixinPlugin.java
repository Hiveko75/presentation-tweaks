package io.github.hiveko.presentationtweaks.skyfade;

import java.util.List;
import java.util.Set;

import io.github.hiveko.presentationtweaks.Overlaps;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * For the sky fade's own mixin list (presentation-tweaks.sky-fade.mixins.json). Nothing is applied while the separate
 * Sky Fade mod is installed ({@link Overlaps}) or without Sodium. The terrain mixins are applied only with a Sodium version this jar was
 * made for ({@link SodiumCheck}). The sky mixins (horizon cover and haze ring) do not touch Sodium; the Voxy hook
 * applies unless Atmospherics is installed.
 */
public class SkyFadeMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (Overlaps.installed(Overlaps.SKY_FADE) != null || !SodiumCheck.sodium()) return false;
        if (mixinClassName.endsWith(".SkyRendererMixin") || mixinClassName.endsWith(".FogRendererMixin")
                || mixinClassName.endsWith(".AtmosphericFogMixin")) return true;
        // The Voxy hook: Atmospherics changes the same spot in Voxy, so with Atmospherics it is left to that mod.
        if (mixinClassName.endsWith(".VoxyFogCutoffMixin")) {
            return !FabricLoader.getInstance().isModLoaded("atmospherics");
        }
        return SodiumCheck.matches();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
