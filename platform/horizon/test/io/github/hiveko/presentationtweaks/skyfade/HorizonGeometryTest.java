package io.github.hiveko.presentationtweaks.skyfade;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HorizonGeometryTest {
    @Test
    void coverKeepsItsProgressUntilTheLevelChanges() {
        var state = new CoverState();
        Object level = new Object();
        state.enterLevel(level);
        state.cover(10f, 4f, 0f);
        state.enterLevel(level);
        state.cover(20f, 8f, 0f);
        assertEquals(10f, state.coverStart);
        assertEquals(4f, state.coverEnd);
        state.enterLevel(new Object());
        state.cover(20f, 8f, 0f);
        assertEquals(20f, state.coverStart);
        assertEquals(8f, state.coverEnd);
    }

    private record Point(float x, float y, float z, float opacity) {}

    @Test
    void bandFacesInwardAndFadesFromClearToSolid() {
        List<Point> points = new ArrayList<>();
        HorizonGeometry.band((x, y, z, a) -> points.add(new Point(x, y, z, a)));
        assertEquals(192, points.size());
        for (int i = 0; i < points.size(); i += 4) {
            var a = points.get(i);
            var b = points.get(i + 1);
            var c = points.get(i + 2);
            var d = points.get(i + 3);
            assertEquals(1, Math.hypot(a.x(), a.z()), 1e-6);
            assertTrue(a.x() * b.z() - a.z() * b.x() < 0);
            assertEquals(a.x(), d.x());
            assertEquals(b.z(), c.z());
            assertEquals(a.opacity(), b.opacity());
            assertEquals(c.opacity(), d.opacity());
            assertTrue(a.y() > c.y());
            assertTrue(a.opacity() < c.opacity());
        }
        assertEquals(0f, points.getFirst().opacity());
        assertEquals(1f, points.getLast().opacity());
    }

    @Test
    void bowlClosesAtTheRim() {
        List<Point> points = new ArrayList<>();
        HorizonGeometry.bowl((x, y, z, a) -> points.add(new Point(x, y, z, a)));
        assertEquals(18, points.size());
        assertEquals(new Point(0, -4, 0, 1), points.getFirst());
        for (var p : points.subList(1, points.size())) {
            assertEquals(0f, p.y());
            assertEquals(1f, p.opacity());
            assertEquals(1, Math.hypot(p.x(), p.z()), 1e-6);
        }
        assertEquals(points.get(1).x(), points.getLast().x());
        assertEquals(points.get(1).z(), points.getLast().z(), 1e-6);
    }

    @Test
    void coverEasesButSnapsOnWorldChangeOrLongPause() {
        var state = new CoverState();
        state.cover(15, 10, 0);
        state.cover(-1, -8, 0);
        assertEquals(15f, state.coverStart);
        state.cover(-1, -8, 0.35f);
        assertEquals(-1 + 16 * Math.exp(-1), state.coverStart, 1e-5);
        state.cover(-1, -8, 6);
        assertEquals(-8f, state.coverEnd, 1e-5);
        state.reset();
        state.cover(40, 20, 0);
        assertEquals(20f, state.coverEnd);
    }

    @Test
    void earlyCloudCopyDoesNotQualifyAsARecentGameDraw() {
        CloudFrame frame = new CloudFrame();
        frame.beginCopy();
        frame.gameDrew();
        frame.endCopy();
        frame.completed();
        org.junit.jupiter.api.Assertions.assertTrue(frame.drawn());
        org.junit.jupiter.api.Assertions.assertFalse(frame.recent());
        frame.newFrame();
        org.junit.jupiter.api.Assertions.assertFalse(frame.drawn());
        frame.gameDrew();
        org.junit.jupiter.api.Assertions.assertTrue(frame.recent());
        frame.fail(new IllegalStateException("test failure"));
        org.junit.jupiter.api.Assertions.assertTrue(frame.failed());
        org.junit.jupiter.api.Assertions.assertFalse(frame.wanted());
    }
}
