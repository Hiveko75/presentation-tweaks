package io.github.hiveko.presentationtweaks;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Leaves a tweak's mixins out when a mod that clashes with it is installed ({@link Overlaps}): glowing trims with
 * another glowing trims mod, no floating fire with Tightfire. Every other tweak is applied whatever else is
 * installed.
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
        if (mixinClassName.endsWith(".SodiumFireOffsetMixin")) {
            LoggerFactory.getLogger("Presentation Tweaks")
                    .info("No floating fire: Sodium's chunk builder is hooked and brings its own world copy");
        }
    }
}
