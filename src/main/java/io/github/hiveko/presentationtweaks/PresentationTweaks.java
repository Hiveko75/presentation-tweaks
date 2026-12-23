package io.github.hiveko.presentationtweaks;

import io.github.hiveko.presentationtweaks.fire.TightFire;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.fabricmc.api.ClientModInitializer;

/**
 * Runs once when the game starts. The other tweaks need no start-up step (their hooks read the switches when they
 * run); no floating fire sets up the fire block here, after the game has registered its blocks, and the sky fade says in
 * the log what it found and hooks Distant Horizons.
 */
public class PresentationTweaks implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TightFire.apply(false);
        SkyFade.start();
    }
}
