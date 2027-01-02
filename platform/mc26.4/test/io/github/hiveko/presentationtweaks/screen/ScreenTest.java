package io.github.hiveko.presentationtweaks.screen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.fxaa.Fxaa;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.config.HorizonFadeRows;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScreenTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void groupsScaleWithLabelsAndChangesSurviveClosing(@TempDir Path config) throws Throwable {
        boolean vanilla = Boolean.getBoolean("screen.vanilla");
        var loader = mock(FabricLoader.class);
        when(loader.getConfigDir()).thenReturn(config);
        when(loader.isModLoaded("sodium")).thenReturn(true);
        when(loader.isModLoaded("voxy")).thenReturn(true);
        when(loader.isModLoaded("atmospherics")).thenReturn(vanilla);
        when(loader.isModLoaded("distanthorizons")).thenReturn(true);
        var mc = mock(Minecraft.class);
        setField(Minecraft.class, mc, "options", mock(net.minecraft.client.Options.class));
        setField(Minecraft.class, mc, "gui", mock(net.minecraft.client.gui.Gui.class));
        try (var fabric = mockStatic(FabricLoader.class); var game = mockStatic(Minecraft.class);
             var sky = mockStatic(SkyFade.class); var effect = mockStatic(FxaaCompat.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            game.when(Minecraft::getInstance).thenReturn(mc);
            sky.when(SkyFade::vanillaFog).thenReturn(vanilla);
            sky.when(SkyFade::fullExtras).thenReturn(!vanilla);
            sky.when(SkyFade::skyExtras).thenReturn(!vanilla);
            sky.when(SkyFade::dhFog).thenReturn(!vanilla);
            sky.when(SkyFade::cloudPicture).thenReturn(!vanilla);
            sky.when(() -> SkyFade.activeWith(true)).thenReturn(true);
            Tweaks.reload();
            var font = mock(Font.class);
            var screen = new TweaksScreen(null);
            setField(Screen.class, screen, "font", font);
            var rows = new ArrayList<List<AbstractWidget>>();
            var list = mock(OptionsList.class);
            doAnswer(call -> {
                rows.add(call.getArgument(0));
                return RETURNS_DEFAULTS.answer(call);
            }).when(list).addSmall(anyList());
            setField(OptionsSubScreen.class, screen, "list", list);
            screen.addOptions();
            verify(list, times(4)).addHeader(any());
            assertEquals(2, rows.getFirst().size());
            assertEquals(155, rows.getFirst().getFirst().getWidth());
            var fxaa = (Button) rows.getFirst().getFirst();
            fxaa.onPress(null);
            assertEquals(Fxaa.OFF, Tweaks.fxaaLevel());
            var names = (Button) rows.get(1).getFirst();
            names.onPress(null);
            assertFalse(Tweaks.cleanNameTags());
            names.onPress(null);
            assertTrue(Tweaks.cleanNameTags());
            var sliders = rows.stream().flatMap(List::stream).filter(AbstractSliderButton.class::isInstance)
                    .map(AbstractSliderButton.class::cast).toList();
            assertEquals(vanilla ? 2 : 3, sliders.size());
            var bloom = sliders.getFirst();
            assertFalse(bloom.active);
            move(bloom, 0);
            assertEquals(0, BloomSettings.percent());
            move(bloom, 0.6);
            assertEquals(60, BloomSettings.percent());
            move(bloom, 0.6);
            move(bloom, 0.55);
            assertEquals(55, BloomSettings.percent());
            if (!vanilla) {
                move(sliders.getLast(), 0.35);
                assertEquals(0.35f, SkyFadeConfig.dhBiomeFogMax());
            }
            // the bloom's "Sun and moon" waits while the halo does its work
            var all = rows.stream().flatMap(List::stream).filter(Button.class::isInstance).map(Button.class::cast).toList();
            var halo = byKey(all, SkyHalo.KEY);
            var bloomSky = byKey(all, BloomSettings.SKY_KEY);
            assertTrue(SkyHalo.on());
            assertFalse(bloomSky.active);
            move(bloom, 0.5);
            assertFalse(bloomSky.active);
            halo.onPress(null);
            assertFalse(SkyHalo.on());
            assertEquals(byKey(all, BloomSettings.DARK_KEY).active, bloomSky.active);
            halo.onPress(null);
            assertFalse(bloomSky.active);
            var width = sliders.get(1);
            assertTrue(width.active);
            move(width, 0);
            assertFalse(rows.getLast().getFirst().active);
            move(width, 0);
            move(width, 0.75);
            move(width, 0.75);
            assertTrue(rows.getLast().getFirst().active);
            int start = rows.indexOf(List.of(width)) + 1;
            for (var row : rows.subList(start, rows.size())) {
                for (var widget : row) {
                    if (widget instanceof Button button && button.active) button.onPress(null);
                }
            }
            assertEquals(SkyFadeConfig.VOXY_PAUSE_ALWAYS, SkyFadeConfig.voxyPause());
            sky.when(SkyFade::voxyNeedsChunks).thenReturn(true);
            screen.tick();
            sky.when(SkyFade::voxyNeedsChunks).thenReturn(false);
            screen.tick();
            var horizon = (HorizonFadeRows) getField(TweaksScreen.class, screen, "horizonFade");
            horizon.apply();
            horizon.apply();
            assertEquals(24, SkyFadeConfig.fadeWidth());
            var reload = java.lang.invoke.MethodHandles.privateLookupIn(TweaksScreen.class, java.lang.invoke.MethodHandles.lookup())
                    .findStatic(TweaksScreen.class, "reloadAfterReplaced", java.lang.invoke.MethodType.methodType(void.class));
            try (var pending = mockStatic(HorizonFadeRows.class)) {
                reload.invokeExact();
                mc.level = mock(net.minecraft.client.multiplayer.ClientLevel.class);
                reload.invokeExact();
                mc.player = mock(net.minecraft.client.player.LocalPlayer.class);
                reload.invokeExact();
                mc.gameMode = mock(net.minecraft.client.multiplayer.MultiPlayerGameMode.class);
                reload.invokeExact();
                mc.level = null;
                reload.invokeExact();
                mc.player = null;
                mc.gameMode = null;
                io.github.hiveko.presentationtweaks.StaticCalls.assertCalls(pending, HorizonFadeRows::reloadIfNeeded, times(2));
            }
            assertTrue(HorizonFadeRows.reloadPending());
            rows.clear();
            when(font.width(any(Component.class))).thenReturn(200);
            screen.addOptions();
            assertEquals(1, rows.getFirst().size());
            assertEquals(310, rows.getFirst().getFirst().getWidth());
            int horizonStart = java.util.stream.IntStream.range(0, rows.size())
                    .filter(i -> rows.get(i).getFirst() instanceof AbstractSliderButton).skip(1).findFirst().orElseThrow();
            for (int click = 0; click < 3; click++) {
                for (var row : rows.subList(horizonStart + 1, rows.size())) {
                    for (var widget : row) {
                        if (widget instanceof Button button && button.active) button.onPress(null);
                    }
                }
            }
            try (var pending = mockStatic(HorizonFadeRows.class)) {
                pending.when(HorizonFadeRows::reloadPending).thenReturn(true);
                screen.removed();
                verify(mc).schedule(any(Runnable.class));
                screen.onClose();
                screen.removed();
                verify(mc).schedule(any(Runnable.class));
                io.github.hiveko.presentationtweaks.StaticCalls.assertCalls(pending, HorizonFadeRows::reloadIfNeeded);
            }
            Tweaks.setSkyFadeOnly(false);
            sky.when(SkyFade::fullExtras).thenReturn(false);
            sky.when(SkyFade::skyExtras).thenReturn(false);
            sky.when(SkyFade::dhFog).thenReturn(false);
            rows.clear();
            var minimal = new HorizonFadeRows();
            minimal.add(list, font);
            var position = (AbstractSliderButton) rows.getFirst().getFirst();
            move(position, 0.5);
            minimal.apply();
            assertTrue(Tweaks.skyFade());
            when(loader.isModLoaded("sodium")).thenReturn(false);
            rows.clear();
            var blocked = new HorizonFadeRows();
            blocked.add(list, font);
            blocked.apply();
            assertEquals(1, rows.size());
            assertFalse(rows.getFirst().getFirst().active);
        }
    }

    private static Button byKey(List<Button> buttons, String key) {
        return buttons.stream().filter(b -> b.getMessage().toString().contains("option." + key + "'")).findFirst().orElseThrow();
    }

    private static void move(AbstractSliderButton slider, double value) throws Exception {
        setField(AbstractSliderButton.class, slider, "value", value);
        for (String action : List.of("applyValue", "updateMessage")) {
            var method = slider.getClass().getDeclaredMethod(action);
            method.setAccessible(true);
            method.invoke(slider);
        }
    }

    private static void setField(Class<?> type, Object target, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object getField(Class<?> type, Object target, String name) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
