package io.github.hiveko.presentationtweaks;

import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.fabricmc.api.ClientModInitializer;

/**
 * Runs once when the game starts. The other tweaks need no start-up step (their hooks read the switches when they
 * run); no floating fire sets up the fire block here, after the game has registered its blocks.
 */
public class PresentationTweaks implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TightFire.apply(false);
    }
}
