package io.github.hiveko.presentationtweaks;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.fire.FireCompat;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import io.github.hiveko.presentationtweaks.gui.ButtonFocus;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ClientAdapterTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void losingOptionalMouseSupportNeverPreventsVisualInitialization() {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var fire = mockStatic(TightFire.class); var sky = mockStatic(SkyFade.class);
                 var buttons = mockStatic(ButtonFocus.class)) {
                buttons.when(ButtonFocus::init).thenAnswer(call -> null).thenThrow(new LinkageError("screen API"));
                var mod = new PresentationTweaks();
                mod.onInitializeClient();
                mod.onInitializeClient();
                assertCalls(buttons, ButtonFocus::init, times(2));
                assertCalls(fire, () -> TightFire.apply(false), times(2));
                assertCalls(sky, SkyFade::start, times(2));
            }
        }
    }

    @Test
    void changingFireOffsetsInvalidatesTheCurrentWorldOnce() throws ReflectiveOperationException {
        var mc = mock(Minecraft.class);
        var calls = new AtomicInteger();
        // Extraction became a separate stage in 26.2.
        for (String name : new String[]{"levelRenderer", "levelExtractor"}) {
            java.lang.reflect.Field field;
            try {
                field = Minecraft.class.getDeclaredField(name);
            } catch (NoSuchFieldException otherVersion) {
                continue;
            }
            field.setAccessible(true);
            field.set(mc, mock(field.getType(), call -> {
                if (call.getMethod().getName().equals("allChanged")) calls.incrementAndGet();
                return RETURNS_DEFAULTS.answer(call);
            }));
        }
        assertNotNull(FireCompat.offsetFunction());
        FireCompat.redrawWorld(mc);
        assertEquals(1, calls.get());
    }
}
