package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.renderpearl.api.textures.GpuTextureView;

/**
 * The game's vignette as it stands in this frame's HUD ({@code VignetteFinder.fullScreenVignette}).
 *
 * @param element the HUD element itself, so the HUD drawer can leave out exactly this one
 * @param texture the texture the game would draw it with
 * @param linear  whether that texture is read smoothly
 * @param color   the colour it is multiplied with, as ARGB
 */
record HudVignette(Object element, GpuTextureView texture, boolean linear, int color) {}
