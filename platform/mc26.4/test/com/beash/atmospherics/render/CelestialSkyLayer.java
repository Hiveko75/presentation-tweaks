package com.beash.atmospherics.render;

import com.mojang.renderpearl.api.commands.RenderPass;

/** Stand-in for the interface Atmospherics puts on the game's SkyRenderer; only the method the sky fade calls. */
public interface CelestialSkyLayer {
    void atmospherics$drawPendingHorizonLayer(RenderPass pass);
}
