package io.github.hiveko.presentationtweaks.gui;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.Test;

class ButtonFocusTest {
    @Test
    void clearsButtonsOnClickButSlidersOnlyAfterRelease() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var screen = mock(Screen.class);
        var button = mock(Button.class);
        var slider = mock(AbstractSliderButton.class);
        ButtonFocus.afterClick(screen);
        when(screen.getCurrentFocusPath()).thenReturn(ComponentPath.leaf(button));
        ButtonFocus.afterRelease(screen);
        verify(screen, never()).clearFocus();
        ButtonFocus.afterClick(screen);
        when(screen.getCurrentFocusPath()).thenReturn(ComponentPath.path(screen, ComponentPath.leaf(slider)));
        ButtonFocus.afterClick(screen);
        verify(screen).clearFocus();
        ButtonFocus.afterRelease(screen);
        verify(screen, times(2)).clearFocus();
    }

    @Test
    void avoidsTheLegacyHookWithoutBlockingTheNewOwnerProtocol() {
        var loader = mock(FabricLoader.class);
        var mod = mock(ModContainer.class);
        var entry = Optional.of(Path.of("fixture"));
        String root = "io/github/hiveko/vanillafinest/fixes/";
        try (var fabric = mockStatic(FabricLoader.class); var hooks = mockStatic(MouseHooks.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            when(loader.isModLoaded("buttonfix")).thenReturn(true, false);
            ButtonFocus.init();
            ButtonFocus.init();
            hooks.verifyNoInteractions();
            when(loader.isModLoaded("fabric-screen-api-v1")).thenReturn(true);
            ButtonFocus.init();
            assertCalls(hooks, MouseHooks::register);
            when(loader.isModLoaded("fabric-api")).thenReturn(true);
            when(loader.getModContainer("vanilla-finest-fixes")).thenReturn(Optional.of(mod));
            when(mod.findPath(root + "gui/ButtonFocus.class")).thenReturn(entry);
            ButtonFocus.init();
            assertCalls(hooks, MouseHooks::register);
            when(mod.findPath(root + "PatchOwners.class")).thenReturn(entry);
            ButtonFocus.init();
            assertCalls(hooks, MouseHooks::register, times(2));
            when(loader.getModContainer("modpack-patches")).thenReturn(Optional.of(mod));
            when(mod.findPath(root + "PatchOwners.class")).thenReturn(Optional.empty());
            ButtonFocus.init();
            assertCalls(hooks, MouseHooks::register, times(2));
        }
    }
}
