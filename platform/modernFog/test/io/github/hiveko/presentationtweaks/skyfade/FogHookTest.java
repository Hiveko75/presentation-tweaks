package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import io.github.hiveko.presentationtweaks.skyfade.mixin.FogRendererMixin;
import io.github.hiveko.presentationtweaks.skyfade.mixin.VoxyFogCutoffMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import net.minecraft.client.renderer.fog.FogData;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

class FogHookTest {
    @Test
    void horizonUsesTheGamesSunAngleAcrossRenderApis() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.skyfade.mixin.SkyRendererMixin.class;
        var method = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().equals("skyFade$horizon"))
                .findFirst().orElseThrow();
        var draw = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method).bindTo(mock(owner));
        var angles = new java.util.ArrayList<Float>();
        try (var horizon = mockStatic(HorizonRenderer.class, call -> {
            if (call.getMethod().getName().equals("draw")) {
                angles.add((Float) call.getArguments()[call.getArguments().length - 1]);
            }
            return null;
        })) {
            if (method.getParameterCount() == 4) {
                var state = method.getParameterTypes()[1];
                var frame = mock(state);
                state.getField("sunAngle").setFloat(frame, 0.25f);
                draw.invoke(null, frame, null, null);
            } else {
                draw.invoke(null, 0.25f, 0.5f, 0.75f, null, 1f, 0f, null);
            }
            assertEquals(java.util.List.of(0.25f), angles);
        }
    }

    @Test
    void keepsDistantTerrainOnlyInPlainFogWithoutAShaderPack() throws Throwable {
        var owner = VoxyFogCutoffMixin.class;
        var keep = MethodHandles.privateLookupIn(owner, MethodHandles.lookup())
                .findVirtual(owner, "skyFade$keepDistantTerrain", MethodType.methodType(float.class, float.class))
                .bindTo(mock(owner));
        try (var sky = mockStatic(SkyFade.class); var extra = mockStatic(SkyExtras.class);
             var config = mockStatic(SkyFadeConfig.class)) {
            assertEquals(23f, (float) keep.invoke(23f));
            config.when(SkyFadeConfig::voxyKeepTerrain).thenReturn(true);
            assertEquals(23f, (float) keep.invoke(23f));
            extra.when(SkyExtras::plainFog).thenReturn(true);
            assertEquals(Float.MAX_VALUE, (float) keep.invoke(23f));
            sky.when(SkyFade::shaderPack).thenReturn(true);
            assertEquals(23f, (float) keep.invoke(23f));
            assertCalls(sky, SkyFade::voxyHookRan, times(4));
        }
    }

    @Test
    void forwardsBiomeDistancesBeforeDistantHorizonsChangesThem() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.skyfade.mixin.AtmosphericFogMixin.class;
        var method = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().equals("skyFade$note"))
                .findFirst().orElseThrow();
        var note = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method).bindTo(mock(owner));
        var fog = mock(FogData.class);
        fog.environmentalStart = 12f;
        fog.environmentalEnd = 48f;
        try (var sky = mockStatic(SkyExtras.class)) {
            note.invoke(fog, null, null, 128f, null, null);
            assertCalls(sky, () -> SkyExtras.biomeFog(12f, 48f));
        }
    }

    @Test
    void passesTheExactFogInstanceAndHandlesMissingData() throws Throwable {
        var owner = FogRendererMixin.class;
        var method = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().equals("skyFade$fog"))
                .findFirst().orElseThrow();
        var fog = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method).bindTo(mock(owner));
        var data = mock(FogData.class);
        try (var extra = mockStatic(SkyExtras.class)) {
            if (method.getParameterCount() == 8) {
                var color = new Vector4f();
                fog.invoke(null, 12, null, 0f, null, null, data, color);
                assertCalls(extra, () -> SkyExtras.fog(null, null, data, color));
            } else {
                var callback = new CallbackInfoReturnable<FogData>("fog", true);
                fog.invoke(null, 12, null, 0f, null, callback);
                assertCalls(extra, () -> SkyExtras.fog(null, null, null, null));
                callback.setReturnValue(data);
                fog.invoke(null, 12, null, 0f, null, callback);
                assertCalls(extra, () -> SkyExtras.fog(isNull(), isNull(), same(data), any()));
            }
        }
    }
}
