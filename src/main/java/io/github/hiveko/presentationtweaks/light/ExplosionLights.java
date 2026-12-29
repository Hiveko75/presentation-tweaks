package io.github.hiveko.presentationtweaks.light;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehaviorManager;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The explosion lights: one light per big explosion, handed to LambDynamicLights through its interface for other
 * mods. LambDynamicLights loads this class when it starts (entry point {@code lambdynlights:initializer}); without
 * that mod it is never loaded.
 *
 * <p>Kept small on purpose, because every change of a light makes LambDynamicLights draw the blocks around it
 * again. An explosion within {@link #MERGE} blocks of a light that is still on starts that light over, so a chain
 * of TNT is one light, not one per TNT. At most {@link #MAX} lights are on at a time; an explosion beyond that
 * gets none.</p>
 *
 * <p>Everything here runs on the client's main thread.</p>
 */
public final class ExplosionLights implements DynamicLightsInitializer, ExplosionLightHook.Sink {
    private static final int MAX = 16;
    private static final double MERGE = 6.0;

    private final List<ExplosionLight> lights = new ArrayList<>();
    private DynamicLightBehaviorManager manager;
    /** The world the lights are in. Not held on to: a world that is left must be free to go. */
    private WeakReference<Object> world = new WeakReference<>(null);

    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context) {
        this.manager = context.dynamicLightBehaviorManager();
        ExplosionLightHook.install(this);
    }

    /**
     * The older form of the method above. LambDynamicLights for Minecraft 1.21.1 still asks every mod to have it,
     * and calls only the one above; the later versions do not know it, which is why it has no {@code @Override}.
     */
    public void onInitializeDynamicLights(ItemLightSourceManager items) {}

    /**
     * The lights belong to one world. An explosion or a tick of another world (the first after joining or changing
     * dimension, whichever comes first) removes the lights of the world before.
     */
    private void world(Object level) {
        if (this.world.get() == level) return;
        for (ExplosionLight light : this.lights) {
            light.remove();
            this.manager.remove(light);
        }
        this.lights.clear();
        this.world = new WeakReference<>(level);
    }

    @Override
    public void explosion(Object level, double x, double y, double z) {
        if (this.manager == null) return;
        world(level);
        for (ExplosionLight light : this.lights) {
            double dx = light.x - x, dy = light.y - y, dz = light.z - z;
            if (dx * dx + dy * dy + dz * dz <= MERGE * MERGE) {
                light.rearm();
                return;
            }
        }
        if (this.lights.size() >= MAX) return;
        ExplosionLight light = new ExplosionLight(x, y, z);
        this.lights.add(light);
        this.manager.add(light);
    }

    @Override
    public void tick(Object level) {
        if (this.manager == null) return;
        world(level);
        if (this.lights.isEmpty()) return;
        boolean keep = ExplosionLightSettings.on();
        for (Iterator<ExplosionLight> it = this.lights.iterator(); it.hasNext(); ) {
            ExplosionLight light = it.next();
            if (keep && light.tick()) continue;
            light.remove();
            this.manager.remove(light);
            it.remove();
        }
    }
}
