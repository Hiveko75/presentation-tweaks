package io.github.hiveko.presentationtweaks.light;

import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehavior;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * One explosion's light, in the form LambDynamicLights asks for. It stays where the explosion was.
 *
 * <p>The game's big explosion spawns its puffs for 8 ticks, and the last of them burn for about 4 more. The light
 * is at the highest level, 15, while puffs are spawned. It then goes down by 3 a tick (12, 9, 6, 3) and is gone at
 * tick 13. LambDynamicLights draws the blocks around a light again each time the light changes, so that is 6
 * changes. (Until 29 December a switch could turn the dimming off, for 2 changes; Hiveko: "We don't need this
 * switch".)</p>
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
    /**
     * The level LambDynamicLights saw last, or -1 while it has not asked yet. A new light is normally drawn without
     * being asked, but LambDynamicLights looks at far lights only every few ticks and forgets that a light is new
     * when it skips it in its first tick; the first time it does ask, the answer must be "changed".
     */
    private int seen = -1;
    private int age;

    ExplosionLight(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        // One block, the one the explosion's centre is in: LambDynamicLights adds the reach of the light itself, and
        // from one block it gets at most two chunk sections per axis to draw again (a box from floor to ceiling of
        // the coordinates could span the middle of a section and give three).
        int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
        this.box = new BoundingBox(bx, by, bz, bx, by, bz);
    }

    /** A new explosion close by: the light starts over. */
    void rearm() {
        this.age = 0;
        this.luminance = FULL;
    }

    /** One tick later. Returns false when the light is over. */
    boolean tick() {
        this.age++;
        if (this.age >= END) return false;
        this.luminance = this.age > HOLD ? Math.max(0, FULL - 3 * (this.age - HOLD)) : FULL;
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
