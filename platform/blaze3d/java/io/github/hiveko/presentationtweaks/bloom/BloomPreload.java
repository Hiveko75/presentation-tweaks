package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import net.minecraft.client.Minecraft;

/** The bloom's two post chains are fetched when the resources are loaded, and when the slider leaves Off. */
public final class BloomPreload {
    private BloomPreload() {}

    public static void afterLoad() {
        BloomSettings.whenEnabled(BloomPreload::chains, null);
        chains();
    }

    private static void chains() {
        if (RenderSystem.isOnRenderThread()) FxaaCompat.preloadBloom(Minecraft.getInstance());
    }
}
