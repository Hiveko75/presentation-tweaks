package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.fog.FogData;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Under water with Atmospherics the horizon cover is drawn at the end of the sky, over that mod's haze. */
class WaterCoverTest {
    private static MethodHandle hook(String mixin, String name) throws ReflectiveOperationException {
        var owner = Class.forName("io.github.hiveko.presentationtweaks.skyfade.mixin." + mixin);
        var method = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow();
        var handle = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method);
        return Modifier.isStatic(method.getModifiers()) ? handle : handle.bindTo(mock(owner));
    }

    private static void sun(MethodHandle hook) throws Throwable {
        if (hook.type().parameterCount() == 4) {
            var state = hook.type().parameterType(1);
            var frame = mock(state);
            state.getField("sunAngle").setFloat(frame, 0.25f);
            hook.invoke(null, frame, null, null);
        } else {
            hook.invoke(null, 0.25f, 0.5f, 0.75f, null, 1f, 0f, null);
        }
    }

    @Test
    void waitsForTheHazeOnlyUnderWaterWithAtmospherics() throws Throwable {
        var sun = hook("SkyRendererMixin", "skyFade$horizon");
        var end = hook("SkyEndMixin", "skyFade$skyEnd");
        var level = new Object();
        var fog = mock(FogData.class);
        var colour = new Vector4f(0, 0, 1, 1);
        List<Float> drawn = new ArrayList<>();
        try (var fade = mockStatic(SkyFade.class); var horizon = mockStatic(HorizonRenderer.class, call -> {
            if (call.getMethod().getName().equals("draw")) {
                drawn.add((Float) call.getArguments()[call.getArguments().length - 1]);
            }
            return null;
        })) {
            fade.when(SkyFade::atmospherics).thenReturn(true);
            SkyExtras.update(level, fog, colour, true, false);
            sun(sun);
            assertEquals(1, drawn.size(), "without the hook at the end the cover keeps its place");
            end.invoke((CallbackInfo) null);
            assertEquals(1, drawn.size());

            sun(sun);
            assertEquals(1, drawn.size(), "under water it waits");
            end.invoke((CallbackInfo) null);
            assertEquals(List.of(0.25f, 0.25f), drawn);
            end.invoke((CallbackInfo) null);
            assertEquals(2, drawn.size(), "and is drawn once");

            SkyExtras.update(level, fog, colour, false, false);
            sun(sun);
            assertEquals(3, drawn.size(), "above the water nothing changes");
            SkyExtras.update(level, fog, colour, true, false);
            fade.when(SkyFade::atmospherics).thenReturn(false);
            sun(sun);
            assertEquals(4, drawn.size(), "nor without Atmospherics");
            end.invoke((CallbackInfo) null);
            assertEquals(4, drawn.size());
        }
    }
}
