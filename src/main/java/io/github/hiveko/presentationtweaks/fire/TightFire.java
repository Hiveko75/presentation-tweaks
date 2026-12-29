package io.github.hiveko.presentationtweaks.fire;

import java.util.concurrent.atomic.AtomicBoolean;

import io.github.hiveko.presentationtweaks.Overlaps;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.mixin.fire.BlockStateOffsetAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * No floating fire ({@code tight_fire}): fire is drawn against the block it burns on. The game draws fire at the
 * edge of its own block space, so on a block that does not fill its space (a slab, a carpet) or next to a thin one
 * (a fence post) the flames hang in the air.
 * <p>
 * How: the game can shift a block's model by an "offset function" (it does so for grass and flowers), and every
 * renderer asks each block whether it has one. While the switch is on, every state of the fire block has such a
 * function; while it is off, the states are as the game made them. So other blocks are not touched at all, and
 * nothing runs per frame.
 * <p>
 * The shift depends on the block the fire burns on, and the function is not told which world to look in (from
 * 1.21.11 on). Chunks are built on other threads from their own copy of the world, and the live world must not be
 * read from there: it can be a step ahead of that copy, which would shift the fire by what the copy does not show.
 * So the world comes from the renderer that asks:
 * <ul>
 *   <li>the game's block renderer, Fabric API's (which builds the chunks when Fabric API is there and Sodium is not)
 *       and Sodium's chunk builder are hooked at the one place where they call the offset function, and the shift is
 *       worked out from the world copy they hold ({@code mixin.fire});</li>
 *   <li>any other caller on the game's own thread gets the shift from the live world, which is safe there;</li>
 *   <li>any other caller on another thread gets no shift: the fire keeps the game's height there (logged once).</li>
 * </ul>
 * On 1.21.1 the game hands the world to the function, so none of this is needed there.
 * <p>
 * The frame drawn around the fire you aim at moves with the flames ({@code FireOutlineMixin}). What the crosshair
 * hits is not changed: the fire's shape stays the game's, for the game's rules, for clicks and for servers.
 * <p>
 * The frame must not move away from flames that were not moved. Where Sodium builds the chunks and needs the hook
 * (Sodium installed, 1.21.11 and later), the frame therefore follows only once that hook has really worked out a
 * shift, and not when the builder's world cannot be read at all ({@link #chunksKeepGameHeight()}). Without Sodium
 * it follows once the hook into the game's or Fabric API's renderer has worked out one. On 1.21.1 the world is handed
 * over, so the frame always follows there. One neighbour that cannot be read does not count.
 * <p>
 * The shift, from the fire's own state:
 * <ul>
 *   <li>fire on the ground (no side set): down to the top of the block below;</li>
 *   <li>fire on walls: toward the wall block, on each horizontal axis that has a wall on exactly one side;</li>
 *   <li>fire under a ceiling only (no wall): up to the underside of the block above.</li>
 * </ul>
 * The idea is the Tightfire mod's (AmyMialee); the code is written anew and works differently (Tightfire sets the
 * function once when the game registers its blocks, so it cannot be switched, and reads the live world from any
 * thread).
 */
public final class TightFire {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    /** A gap smaller than this (blocks) counts as none. */
    private static final double MIN_GAP = 1.0E-4;

    /**
     * Sodium builds the chunks and this Minecraft version needs the hook into its builder for the shift. Asked once
     * (mod id {@code sodium}, as in {@code MixinPlugin}).
     */
    private static final boolean EXPECT_SODIUM_HOOK =
            FireCompat.SODIUM_HOOK && FabricLoader.getInstance().isModLoaded("sodium");

    /** The same without Sodium: the shift comes from the hook into the game's or Fabric API's block renderer. */
    private static final boolean EXPECT_GAME_HOOK =
            FireCompat.SODIUM_HOOK && !FabricLoader.getInstance().isModLoaded("sodium");

    /** Whether the fire block's states carry the offset function right now. */
    private static volatile boolean installed;
    /** Sodium's hook has worked out a shift from the builder's own world at least once. */
    private static final AtomicBoolean CHUNK_BUILDER_ANSWERS = new AtomicBoolean();
    /** Sodium's hook is in, but the builder's world cannot be read at all. */
    private static final AtomicBoolean CHUNK_BUILDER_HAS_NO_WORLD = new AtomicBoolean();
    /** The hook into the game's or Fabric API's block renderer has worked out a shift at least once. */
    private static volatile boolean gameRendererAnswers;
    /** The offset function was asked from a thread that is not the game's own (only for the one log line). */
    private static final AtomicBoolean ASKED_FROM_OTHER_THREAD = new AtomicBoolean();

    private TightFire() {}

    private static boolean firstReport(AtomicBoolean reported) {
        // Most calls come from chunk workers after the first report. Only read the flag then.
        return !reported.get() && reported.compareAndSet(false, true);
    }

    public static boolean installed() {
        return installed;
    }

    /** Whether this block is fire that is drawn shifted right now. The block comes first: it is the cheap test. */
    public static boolean shifts(BlockState state) {
        return state.getBlock() == Blocks.FIRE && installed;
    }

    /**
     * Brings the fire block in line with the switch: sets or removes the offset function on each of its states.
     * With {@code redraw}, the world is drawn again when that changed something, so the change shows at once.
     * Called when the game starts and when the switch is changed on the settings screen (render thread).
     */
    public static void apply(boolean redraw) {
        boolean want = Tweaks.tightFire() && Overlaps.installed(Overlaps.TIGHT_FIRE) == null;
        if (want == installed) return;
        States.set(want ? FireCompat.offsetFunction() : null);
        installed = want;
        if (redraw) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) FireCompat.redrawWorld(mc);
        }
    }

    /**
     * The one place that names the accessor mixin, in a class of its own: it is only loaded when the function is
     * really set, which never happens while Tightfire is installed and the mixin is left out.
     */
    private static final class States {
        static void set(BlockBehaviour.OffsetFunction function) {
            for (BlockState state : Blocks.FIRE.getStateDefinition().getPossibleStates()) {
                ((BlockStateOffsetAccessor) (Object) state).presentationTweaks$setOffsetFunction(function);
            }
        }
    }

    /**
     * The shift for a caller that brought no world (the offset function itself, from 1.21.11 on): from the live
     * world on the game's own thread, none on any other thread.
     */
    public static Vec3 offsetWithoutWorld(BlockState fire, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            // Sodium's builder can run a task on this thread too (tryStealTask): while its hook has not answered,
            // its other threads get no shift, so none here either
            return chunksKeepGameHeight() ? Vec3.ZERO : offset(fire, mc.level, pos);
        }
        if (firstReport(ASKED_FROM_OTHER_THREAD)) {
            LOGGER.warn("No floating fire: a renderer asked for the fire's shift from another thread and is not one"
                    + " this mod knows (thread {}). Fire keeps the game's height there.",
                    Thread.currentThread().getName());
        }
        return Vec3.ZERO;
    }

    /**
     * Whether fire in chunks keeps the game's height although the switch is on: Sodium builds the chunks, and its
     * hook has not worked out a shift yet or cannot read the builder's world at all; or, without Sodium, neither the
     * hook into the game's renderer nor the one into Fabric API's has worked out a shift yet. The frame then stays
     * where the game draws it. A hook that does not fit never answers, so this stays true with it.
     * <p>
     * It does not go by who else asks the offset function: a question from some other mod's thread says nothing
     * about the chunks. Always false on 1.21.1.
     */
    public static boolean chunksKeepGameHeight() {
        if (EXPECT_SODIUM_HOOK) return CHUNK_BUILDER_HAS_NO_WORLD.get() || !CHUNK_BUILDER_ANSWERS.get();
        return EXPECT_GAME_HOOK && !gameRendererAnswers;
    }

    /** The shift for the hooks into the game's and Fabric API's block renderers, from the world they were handed. */
    public static Vec3 offsetFromRenderer(BlockState fire, BlockGetter level, BlockPos pos) {
        if (!gameRendererAnswers) gameRendererAnswers = true;
        return offset(fire, level, pos);
    }

    /** From Sodium's hook, each time it has the builder's world for a fire block. Logs the first time. */
    public static void chunkBuilderAnswered() {
        if (!firstReport(CHUNK_BUILDER_ANSWERS)) return;
        LOGGER.info("No floating fire: Sodium's chunk builder is hooked and brings its own world copy");
    }

    /** From Sodium's hook, once, when the builder's world cannot be read at all. */
    public static void chunkBuilderHasNoWorld(String why) {
        if (!firstReport(CHUNK_BUILDER_HAS_NO_WORLD)) return;
        LOGGER.warn("No floating fire: Sodium's chunk builder is hooked, but {}. Fire in chunks keeps the game's"
                + " height, and so does the frame around it.", why);
    }

    /** How far the fire at {@code pos} is shifted, in blocks. {@link Vec3#ZERO} itself when it is not shifted. */
    public static Vec3 offset(BlockState fire, BlockGetter level, BlockPos pos) {
        if (level == null) return Vec3.ZERO;
        boolean north = fire.getValue(FireBlock.NORTH);
        boolean east = fire.getValue(FireBlock.EAST);
        boolean south = fire.getValue(FireBlock.SOUTH);
        boolean west = fire.getValue(FireBlock.WEST);
        boolean wall = north || east || south || west;
        if (!wall && !fire.getValue(FireBlock.UP)) {
            double down = gap(level, pos.below(), Direction.Axis.Y, true);
            return down == 0 ? Vec3.ZERO : new Vec3(0, -down, 0);
        }
        return wallOffset(level, pos, north, east, south, west, wall);
    }

    private static Vec3 wallOffset(BlockGetter level, BlockPos pos, boolean north, boolean east,
                                   boolean south, boolean west, boolean wall) {
        double x = 0;
        double y = 0;
        double z = 0;
        if (east != west) {
            x = east ? gap(level, pos.east(), Direction.Axis.X, false)
                    : -gap(level, pos.west(), Direction.Axis.X, true);
        }
        if (south != north) {
            z = south ? gap(level, pos.south(), Direction.Axis.Z, false)
                    : -gap(level, pos.north(), Direction.Axis.Z, true);
        }
        if (!wall) y = gap(level, pos.above(), Direction.Axis.Y, false);
        return x == 0 && y == 0 && z == 0 ? Vec3.ZERO : new Vec3(x, y, z);
    }

    /**
     * The empty room between the block at {@code pos} and the side of its block space that faces the fire, along
     * one axis: {@code far} for the side with the higher coordinate (the top of the block below, the east side of
     * the block to the west). 0 for a full block, for air and for a block with no shape, and for another fire
     * (its shape is never asked for, so one fire cannot send the check on to the next).
     */
    private static double gap(BlockGetter level, BlockPos pos, Direction.Axis axis, boolean far) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof BaseFireBlock) return 0;
        VoxelShape shape = state.getShape(level, pos);
        if (shape == Shapes.block() || shape.isEmpty()) return 0;
        double gap = far ? 1.0 - shape.max(axis) : shape.min(axis);
        return gap > MIN_GAP && gap < 1.0 ? gap : 0;
    }

    /**
     * The shape of the frame drawn around the block the crosshair is on: for shifted fire, moved with the flames.
     * Only the drawn frame; what the crosshair hits is the game's shape. Not moved while the flames in chunks keep
     * the game's height ({@link #chunksKeepGameHeight()}). Called on the game's own thread with the live world.
     */
    public static VoxelShape outline(VoxelShape shape, BlockState state, BlockGetter level, BlockPos pos) {
        if (!shifts(state) || shape.isEmpty() || chunksKeepGameHeight()) return shape;
        Vec3 offset = offset(state, level, pos);
        return offset == Vec3.ZERO ? shape : shape.move(offset.x, offset.y, offset.z);
    }
}
