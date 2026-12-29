package io.github.hiveko.presentationtweaks.skyfade;

import static org.mockito.Mockito.*;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogFalloff;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiMutableFogRenderParam;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import io.github.hiveko.presentationtweaks.skyfade.compat.DhFog;
import org.junit.jupiter.api.Test;

class DistantFogTest {
    @Test
    void scalesBlockDistancesOnlyWhenAStrictlyPositiveChunkRangeIsAvailable() throws ReflectiveOperationException {
        var ctor = DhFog.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        var hook = ctor.newInstance();
        var config = DhApi.Delayed.class.getField("configs");
        var previous = config.get(null);
        var value = mock(DhApiBeforeFogRenderEvent.EventParam.class);
        var far = mock(DhApiMutableFogRenderParam.class);
        when(value.getFogRenderParam()).thenReturn(far);
        var event = mock(DhApiCancelableEventParam.class);
        DhApiCancelableEventParam.class.getField("value").set(event, value);
        try (var sky = mockStatic(SkyExtras.class); var settings = mockStatic(SkyFadeConfig.class)) {
            config.set(null, null);
            hook.beforeRender(event);
            sky.when(SkyExtras::dhBiomeFog).thenReturn(new float[]{64f, 96f});
            hook.beforeRender(event);
            config.set(null, mock(config.getType(), RETURNS_DEEP_STUBS));
            var range = DhApi.Delayed.configs.graphics().chunkRenderDistance();
            when(range.getValue()).thenReturn(null, 0, 8);
            settings.when(SkyFadeConfig::dhBiomeFogMax).thenReturn(0.75f);
            hook.beforeRender(event);
            hook.beforeRender(event);
            verifyNoInteractions(far);
            hook.beforeRender(event);
            verify(far).setFarFogFalloff(EDhApiFogFalloff.LINEAR);
            verify(far).setFarFogStartPercent(0.5f);
            verify(far).setFarFogEndPercent(0.75f);
            verify(far).setFarFogMinThickness(0f);
            verify(far).setFarFogMaxThickness(0.75f);
        } finally {
            config.set(null, previous);
        }
    }
}
