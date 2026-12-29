package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;

/**
 * Bloom: the vertices of one creature model on their way into the mark draw (see {@link BloomCreatureGlow}).
 *
 * <p>The model is not drawn straight into the game's buffer a second time: a model that fails half-way through
 * would leave a started vertex or half a face in a buffer the game is about to draw, and nothing can take that back.
 * It is drawn into this list first. Only a model that came through whole is copied on, vertex by vertex, each one
 * complete. One list, used again for every model; render thread only.</p>
 */
final class BloomCreatureMarkBuffer implements VertexConsumer {
    /** Per vertex: x, y, z, u, v, normal x, y, z. */
    private float[] numbers = new float[8 * 256];
    /** Per vertex: colour, overlay, light (the last two packed as the game packs them). */
    private int[] words = new int[3 * 256];
    private int count;

    void clear() {
        this.count = 0;
    }

    int count() {
        return this.count;
    }

    /** Copies every vertex on. A model of a kind that would not fill a creature vertex has none in here. */
    void copyTo(VertexConsumer out) {
        for (int vertex = 0; vertex < this.count; vertex++) {
            int n = vertex * 8, w = vertex * 3;
            out.addVertex(this.numbers[n], this.numbers[n + 1], this.numbers[n + 2], this.words[w],
                    this.numbers[n + 3], this.numbers[n + 4], this.words[w + 1], this.words[w + 2],
                    this.numbers[n + 5], this.numbers[n + 6], this.numbers[n + 7]);
        }
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if ((this.count + 1) * 8 > this.numbers.length) {
            this.numbers = Arrays.copyOf(this.numbers, this.numbers.length * 2);
            this.words = Arrays.copyOf(this.words, this.words.length * 2);
        }
        int n = this.count * 8, w = this.count * 3;
        this.numbers[n] = x;
        this.numbers[n + 1] = y;
        this.numbers[n + 2] = z;
        this.numbers[n + 3] = 0.0F;
        this.numbers[n + 4] = 0.0F;
        this.numbers[n + 5] = 0.0F;
        this.numbers[n + 6] = 1.0F;
        this.numbers[n + 7] = 0.0F;
        this.words[w] = -1;
        this.words[w + 1] = 0;
        this.words[w + 2] = 0;
        this.count++;
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return this.setColor((alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | (blue & 0xFF));
    }

    @Override
    public VertexConsumer setColor(int colour) {
        if (this.count > 0) this.words[(this.count - 1) * 3] = colour;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        if (this.count > 0) {
            this.numbers[(this.count - 1) * 8 + 3] = u;
            this.numbers[(this.count - 1) * 8 + 4] = v;
        }
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        if (this.count > 0) this.words[(this.count - 1) * 3 + 1] = (u & 0xFFFF) | (v & 0xFFFF) << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        if (this.count > 0) this.words[(this.count - 1) * 3 + 2] = (u & 0xFFFF) | (v & 0xFFFF) << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        if (this.count > 0) {
            int n = (this.count - 1) * 8;
            this.numbers[n + 5] = x;
            this.numbers[n + 6] = y;
            this.numbers[n + 7] = z;
        }
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }
}
