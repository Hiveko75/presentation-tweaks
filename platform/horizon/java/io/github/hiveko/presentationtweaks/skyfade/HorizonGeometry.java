package io.github.hiveko.presentationtweaks.skyfade;

/** The inward-facing band and solid bowl use the same positions on every sky renderer. */
final class HorizonGeometry {
    static final int SEGMENTS = 16;
    static final int ROWS = 3;

    private HorizonGeometry() {}

    interface Vertex {
        void add(float x, float y, float z, float opacity);
    }

    private static float ease(float u) {
        return u * u * (3f - 2f * u);
    }

    static void band(Vertex vertex) {
        for (int row = 0; row < ROWS; row++) {
            float top = row / (float) ROWS;
            float bottom = (row + 1) / (float) ROWS;
            for (int i = 0; i < SEGMENTS; i++) {
                double a = (i + 1) * (Math.PI * 2.0 / SEGMENTS);
                double b = i * (Math.PI * 2.0 / SEGMENTS);
                float ax = (float) Math.cos(a), az = (float) Math.sin(a);
                float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
                vertex.add(ax, -top, az, ease(top));
                vertex.add(bx, -top, bz, ease(top));
                vertex.add(bx, -bottom, bz, ease(bottom));
                vertex.add(ax, -bottom, az, ease(bottom));
            }
        }
    }

    static void bowl(Vertex vertex) {
        vertex.add(0f, -4f, 0f, 1f);
        for (int i = SEGMENTS; i >= 0; i--) {
            double angle = i * (Math.PI * 2.0 / SEGMENTS);
            vertex.add((float) Math.cos(angle), 0f, (float) Math.sin(angle), 1f);
        }
    }
}
