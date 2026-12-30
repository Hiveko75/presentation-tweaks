package io.github.hiveko.presentationtweaks.fxaa;

import java.lang.reflect.Method;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Leaves out cbbg's last step for a frame that FXAA has already rounded to 8 bits.
 * <p>
 * cbbg keeps the main picture in 16 bits and, when the frame is shown, rounds it to 8 bits with noise in a pass of
 * its own. After FXAA the finished picture has 8 bits already. That pass could then only copy it, or add noise to it
 * where cbbg raises its strength (menus with a blurred background), so it is skipped and the game shows the picture
 * as it is. The same goes for screenshots.
 * <p>
 * How: cbbg's drawing first asks its own {@code CbbgClient.isEnabled()}, and with "no" it hands on the picture it
 * was given. {@code CbbgLastStepMixin} answers "no" there, only between the end of one frame and the start of the
 * next, and only while the FXAA result is the main picture. While a frame is drawn, and when the main picture is
 * made anew (the result is gone by then), cbbg gets its real answer and keeps its 16 bits.
 * <p>
 * cbbg's demo mode keeps its last step, because its dividing line is drawn there. Read in cbbg 1.5.0 for 26.3, 26.2,
 * 26.1 and 1.21.11. Not used on 26.4, where Hiveko's build of cbbg does the same itself.
 */
public final class CbbgLastStep {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    private static boolean failed = false;
    private static boolean announced = false;

    // Resolve only after the first eight-bit frame. The setting itself can change between frames.
    private static final class Cbbg {
        private static final Method MODE = findMode();

        private static Method findMode() {
            try {
                return Class.forName("com.qb20nh.cbbg.CbbgClient").getMethod("getEffectiveMode");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                unreadable(e);
                return null;
            }
        }
    }

    private CbbgLastStep() {}

    /** Whether cbbg has nothing left to do for the finished picture. */
    public static boolean unnecessary() {
        if (!FxaaCompat.finishedPictureIsEightBit() || demo()) return false;
        if (!announced) {
            announced = true;
            LOGGER.info("cbbg's last step is skipped for frames FXAA has already rounded to 8 bits");
        }
        return true;
    }

    /** cbbg's demo mode; its setting is an enum whose class name changes from file to file, its value names do not. */
    private static boolean demo() {
        if (Cbbg.MODE == null || failed) return false;
        try {
            return Cbbg.MODE.invoke(null) instanceof Enum<?> value && "DEMO".equals(value.name());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            unreadable(e);
            return false;
        }
    }

    private static void unreadable(Throwable cause) {
        LOGGER.warn("cbbg's mode could not be read; its demo mode is not recognised", cause);
    }
}
