package io.github.hiveko.presentationtweaks;

import io.github.hiveko.presentationtweaks.msaa.Msaa;
import io.github.hiveko.presentationtweaks.msaa.MsaaHooks;
import java.util.List;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Leaves a tweak's mixins out when a mod that clashes with it is installed ({@link Overlaps}): glowing trims with
 * another glowing trims mod, no floating fire with Tightfire, anti-aliasing with Salt's Anti Aliasing. Every other
 * tweak is applied whatever else is installed. The hook into Sodium's chunk builder is only let in when Sodium (mod
 * id {@code sodium}, read in the packs' Sodium 0.8.12 to 0.9.4) is installed.
 */
public class MixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.contains(".mixin.trims.")) return Overlaps.installed(Overlaps.GLOWING_TRIMS) == null;
        if (mixinClassName.endsWith(".SodiumFireOffsetMixin") && !FabricLoader.getInstance().isModLoaded("sodium")) {
            return false;
        }
        if (mixinClassName.contains(".mixin.fxaa.")) return Overlaps.installed(Overlaps.FXAA) == null;
        // Deep hooks in the game's Vulkan code: only with the setting on at start, and never beside Salt's mod.
        if (mixinClassName.contains(".mixin.msaa.")) {
            return Msaa.requested() > 1 && Overlaps.installed(Overlaps.FXAA) == null;
        }
        if (mixinClassName.contains(".mixin.fire.")) return Overlaps.installed(Overlaps.TIGHT_FIRE) == null;
        return true;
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
        if (mixinClassName.contains(".mixin.msaa.")) MsaaHooks.applied(mixinClassName);
    }
}
