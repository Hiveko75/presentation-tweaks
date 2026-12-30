package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.resources.ResourceLocation;

/** What the mob glow asks a draw type of the game ({@code BloomTypeInfoMixin}): its texture and its back faces. */
public interface BloomTypeInfo {
    /** The one texture of the draw type, or null. */
    ResourceLocation presentationTweaks$texture();

    /** Whether back faces are left out. */
    boolean presentationTweaks$culls();
}
