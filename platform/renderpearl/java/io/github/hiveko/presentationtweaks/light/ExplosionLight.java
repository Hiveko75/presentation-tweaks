package io.github.hiveko.presentationtweaks.light;

import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehavior;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * One explosion's light, in the form LambDynamicLights asks for. It stays where the explosion was.
 *
 * <p>The game's big explosion spawns its puffs for 8 ticks, and the last of them burn for about 4 more. The light
 * is at the highest level, 15, while puffs are spawned. With the fade on it then goes down by 3 a tick (12, 9, 6,
 * 3) and is gone at tick 13; with the fade off it stays at 15 until then. LambDynamicLights draws the blocks around
 * a light again each time the light changes, so that is 6 changes or 2.</p>
 *
 * <p>The age is counted on the client's main thread. The level is read on other threads too, while chunk meshes are
 * built, which is why it is volatile.</p>
 */
final class ExplosionLight implements DynamicLightBehavior {
    static final int FULL = 15;
    /** Ticks at the full level: as long as the game's explosion emitter spawns puffs. */
    static final int HOLD = 8;
    /** The tick at which the light is gone. */
    static final int END = 13;

    final double x, y, z;
    private final BoundingBox box;
    private volatile int luminance = FULL;
    private volatile boolean removed;
    /** The level LambDynamicLights saw last. A new light is drawn without being asked whether it changed. */
    private int seen = FULL;
    private int age;

    ExplosionLight(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        // A point: LambDynamicLights adds the reach of the light itself, as it does for its own line lights.
        this.box = new BoundingBox(Mth.floor(x), Mth.floor(y), Mth.floor(z), Mth.ceil(x), Mth.ceil(y), Mth.ceil(z));
    }

    /** A new explosion close by: the light starts over. */
    void rearm() {
        this.age = 0;
        this.luminance = FULL;
    }

    /** One tick later. Returns false when the light is over. */
    boolean tick(boolean fade) {
        this.age++;
        if (this.age >= END) return false;
        this.luminance = fade && this.age > HOLD ? Math.max(0, FULL - 3 * (this.age - HOLD)) : FULL;
        return true;
    }

    void remove() { this.removed = true; }

    @Override
    public double lightAtPos(BlockPos pos, double falloffRatio) {
        double dx = pos.getX() + 0.5 - this.x, dy = pos.getY() + 0.5 - this.y, dz = pos.getZ() + 0.5 - this.z;
        return Math.max(0.0, this.luminance - Math.sqrt(dx * dx + dy * dy + dz * dz) * falloffRatio);
    }

    @Override
    public BoundingBox getBoundingBox() { return this.box; }

    @Override
    public boolean hasChanged() {
        int now = this.luminance;
        if (now == this.seen) return false;
        this.seen = now;
        return true;
    }

    @Override
    public boolean isRemoved() { return this.removed; }
}
