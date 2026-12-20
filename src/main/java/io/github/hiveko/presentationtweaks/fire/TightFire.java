package io.github.hiveko.presentationtweaks.fire;

import io.github.hiveko.presentationtweaks.Overlaps;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.mixin.fire.BlockStateOffsetAccessor;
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

/**
 * No floating fire ({@code tight_fire}): fire is drawn against the block it burns on. The game draws fire at the
 * edge of its own block space, so on a block that does not fill its space (a slab, a carpet) or next to a thin one
 * (a fence post) the flames hang in the air.
 * <p>
 * How: the game can shift a block's model by an "offset function" (it does so for grass and flowers). While the
 * switch is on, every state of the fire block has such a function; while it is off, the states are as the game
 * made them. Nothing is hooked into the drawing of blocks:
 * <ul>
 *   <li>other blocks are not touched at all, and with the switch off fire takes the game's own path too;</li>
 *   <li>the function runs only when a chunk section that holds fire is built again, once per fire block: one
 *       neighbour is looked at for fire on the ground, up to four for fire on walls, and a full block ends the
 *       check at once;</li>
 *   <li>nothing runs per frame, except the outline below while the crosshair's ray passes a fire block.</li>
 * </ul>
 * The outline you see when you aim at fire moves with the flames ({@code mixin.fire.FireShapeMixin}), but only in
 * the game's own (client) world: the world's server keeps the game's shape, so nothing changes for the rules of
 * the game, and on a server without the mod nothing is different either.
 * <p>
 * The shift, from the fire's own state:
 * <ul>
 *   <li>fire on the ground (no side set): down to the top of the block below;</li>
 *   <li>fire on walls: toward the wall block, on each horizontal axis that has a wall on exactly one side;</li>
 *   <li>fire under a ceiling only (no wall): up to the underside of the block above.</li>
 * </ul>
 * The idea is the Tightfire mod's (AmyMialee); the code is written anew and works differently (Tightfire sets the
 * function once when the game registers its blocks, so it cannot be switched).
 */
public final class TightFire {
    /**
     * The outline moves at most this far (blocks). A click sends the spot that was hit, and the world's server
     * ignores a click whose spot lies more than one block from the middle of the clicked block; the fire's outline
     * starts half a block from the middle.
     */
    private static final double MAX_OUTLINE_SHIFT = 0.5;
    /** A gap smaller than this (blocks) counts as none. */
    private static final double MIN_GAP = 1.0E-4;

    /** Whether the fire block's states carry the offset function right now. */
    private static volatile boolean installed;

    private TightFire() {}

    public static boolean installed() {
        return installed;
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
     * The fire's outline, moved with the flames. Only for the fire block itself and only when asked for the game's
     * own world: the world's server and the chunk builder get the game's shape.
     */
    public static VoxelShape outline(VoxelShape shape, BlockState state, BlockGetter level, BlockPos pos) {
        if (level == null || level != Minecraft.getInstance().level || state.getBlock() != Blocks.FIRE) return shape;
        if (shape.isEmpty()) return shape;
        Vec3 offset = offset(state, level, pos);
        if (offset == Vec3.ZERO) return shape;
        return shape.move(limit(offset.x), limit(offset.y), limit(offset.z));
    }

    private static double limit(double shift) {
        return Math.max(-MAX_OUTLINE_SHIFT, Math.min(MAX_OUTLINE_SHIFT, shift));
    }
}
