package io.github.hiveko.presentationtweaks.fxaa;

import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VignetteFinderTest {
    @Test
    void onlyOneVignetteAtTheVeryStartCanBeReplaced() {
        var finder = new VignetteFinder<String>();
        assertNull(finder.firstOnly());
        finder.visit("first");
        finder.visit(null);
        assertEquals("first", finder.firstOnly());
        finder.visit("second");
        assertNull(finder.firstOnly());
        var late = new VignetteFinder<String>();
        late.visit(null);
        late.visit("vignette");
        assertNull(late.firstOnly());
    }

    @Test
    void rejectsAnyShiftCropScaleOrRotation() {
        assertTrue(VignetteFinder.coversWindow(0, 0, 800, 600, 800, 600));
        assertTrue(VignetteFinder.fullTexture(0, 0, 1, 1));
        for (int i = 0; i < 4; i++) {
            float[] rect = {0, 0, 800, 600};
            float[] uv = {0, 0, 1, 1};
            rect[i] += 1;
            uv[i] += 0.1f;
            assertFalse(VignetteFinder.coversWindow(rect[0], rect[1], rect[2], rect[3], 800, 600));
            assertFalse(VignetteFinder.fullTexture(uv[0], uv[1], uv[2], uv[3]));
        }
        assertTrue(VignetteFinder.identity(new Matrix3x2f()));
        for (int i = 0; i < 6; i++) {
            float[] matrix = {1, 0, 0, 1, 0, 0};
            matrix[i] += 1;
            assertFalse(VignetteFinder.identity(new Matrix3x2f().set(matrix)));
        }
    }
}
