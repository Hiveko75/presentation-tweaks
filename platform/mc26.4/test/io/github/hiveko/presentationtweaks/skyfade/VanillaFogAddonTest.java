package io.github.hiveko.presentationtweaks.skyfade;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.renderer.fog.FogData;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanillaFogAddonTest {
    @Test
    void adjustsTheReturnedFogDataInsteadOfCreatingAReplacement() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.skyfade.mixin.FogRendererMixin.class;
        var method = java.util.Arrays.stream(owner.getDeclaredMethods())
                .filter(m -> m.getName().equals("skyFade$fog")).findFirst().orElseThrow();
        var hook = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method).bindTo(mock(owner));
        var data = mock(FogData.class);
        var event = new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<>("fog", false, data);
        try (var addon = mockStatic(VanillaFogAddon.class)) {
            hook.invoke(null, 16, null, 0f, null, false, event);
            io.github.hiveko.presentationtweaks.StaticCalls.assertCalls(addon, () -> VanillaFogAddon.fadeWidth(data));
            assertSame(data, event.getReturnValue());
        }
    }

    @Test
    void adjustsOnlyFiniteActiveFogAndPreservesPackOverrides() {
        var loader = mock(FabricLoader.class);
        var data = mock(FogData.class);
        String sampler = "uniform sampler2D SkySampler;\n";
        String read = "vec3 skyColor = texelFetch(SkySampler, pixelCoords, 0).rgb;\n";
        String fog = "  float renderDistanceValue = linear_fog_value(length(p), start, end);\n";
        String end = "fragColor = calculateFinalColor(color);\n";
        String source = sampler + read + fog + end;
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var settings = mockStatic(Tweaks.class); var sky = mockStatic(SkyFade.class);
                 var config = mockStatic(SkyFadeConfig.class)) {
                data.renderDistanceStart = 17;
                data.renderDistanceEnd = 120;
                VanillaFogAddon.fadeWidth(data);
                config.when(SkyFadeConfig::fadeWidth).thenReturn(30);
                VanillaFogAddon.fadeWidth(null);
                VanillaFogAddon.fadeWidth(data);
                sky.when(SkyFade::active).thenReturn(true);
                for (float distance : new float[]{0, -1, Float.NaN, 1e6f}) {
                    data.renderDistanceEnd = distance;
                    VanillaFogAddon.fadeWidth(data);
                    assertEquals(17, data.renderDistanceStart);
                }
                data.renderDistanceEnd = 120;
                VanillaFogAddon.fadeWidth(data);
                assertEquals(90, data.renderDistanceStart);
                data.renderDistanceEnd = 12;
                VanillaFogAddon.fadeWidth(data);
                assertEquals(0, data.renderDistanceStart);
                assertNull(VanillaFogAddon.patch(null));
                assertSame(source, VanillaFogAddon.patch(source));
                settings.when(Tweaks::skyFade).thenReturn(true);
                for (String partial : List.of(end, sampler, read + fog + end, sampler + fog + end, sampler + read + end)) {
                    assertSame(partial, VanillaFogAddon.patch(partial));
                }
                String plain = VanillaFogAddon.patch(source);
                assertTrue(plain.contains("skyColor = sf_skyAt(pixelCoords);"));
                assertTrue(plain.contains(read));
                assertFalse(plain.contains("renderDistanceValue = min("));
                config.when(SkyFadeConfig::cloudsThroughFadeActive).thenReturn(true);
                String clouds = VanillaFogAddon.patch(source);
                assertTrue(clouds.contains("renderDistanceValue = min(renderDistanceValue, 0.5);"));
                assertTrue(clouds.endsWith(end));
            }
        }
    }

    @Test
    void findsTheFogInsertionPointAndSkipsCommentsAndMalformedLines() throws ReflectiveOperationException {
        var lookup = MethodHandles.privateLookupIn(VanillaFogAddon.class, MethodHandles.lookup());
        var fog = (Pattern) lookup.findStaticVarHandle(VanillaFogAddon.class, "RENDER_FOG", Pattern.class).get();
        String statement = "float renderDistanceValue = linear_fog_value(length(p), start, end);";
        for (String newline : List.of("\n", "\r\n")) {
            String prefix = "// " + statement + newline + "\t    " + statement + " // fog" + newline;
            var matcher = fog.matcher(prefix + "    draw();");
            assertTrue(matcher.find());
            assertEquals("\t    ", matcher.group(1));
            assertEquals(prefix.length(), matcher.end());
            assertFalse(matcher.find());
        }
        assertFalse(fog.matcher(" ".repeat(40000) + "float invalid\n").find());
        assertFalse(fog.matcher(statement.replace(";", "") + "\n").find());
    }
}
