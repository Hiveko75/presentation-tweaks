package io.github.hiveko.presentationtweaks;

import io.github.hiveko.presentationtweaks.fire.TightFire;
import io.github.hiveko.presentationtweaks.gui.ButtonFocus;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.LoggerFactory;

/**
 * Runs once after the game registers its blocks. Prepare fire offsets, sky compatibility
 * and the optional Fabric mouse listeners here.
 */
public class PresentationTweaks implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // The pack delegates mouse focus here. Keep this optional adapter independent of both visual features.
        try {
            ButtonFocus.init();
        } catch (RuntimeException | LinkageError failure) {
            LoggerFactory.getLogger("Presentation Tweaks").warn("Mouse focus fix unavailable", failure);
        }
        TightFire.apply(false);
        SkyFade.start();
    }
}
