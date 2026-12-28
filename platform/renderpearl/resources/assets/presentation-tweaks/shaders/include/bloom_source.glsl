#ifndef PT_BLOOM_SOURCE
#define PT_BLOOM_SOURCE
uniform sampler2D DepthSampler;
layout(std140) uniform BloomConfig {
    vec4 BloomParams; // brightness (0 to 1), FXAA enabled, device depth is zero-to-one, width of the glow (0 to 1)
    vec4 InvProjection0;
    vec4 InvProjection1;
    vec4 InvProjection2;
    vec4 InvProjection3;
    vec4 BloomMore; // x: far lights (1: small bright dots beyond about 60 blocks, 0: no glow there). y, z: the blur
                    // chain under test in the left and in the right half of the screen (see BloomSettings).
                    // w: 1 when the two halves differ, and a line is drawn between them
};

// Only an alpha outside the ordinary range emits: the dedicated opaque terrain pipeline writes it, and so does the
// sun and moon shader (core/bloom_sky_light.fsh). Normal bright materials, UI, the rest of the sky and ordinary
// fullbright lighting do not qualify.
// The marker of a light is -8 times how visible it is (fog, cut-out): -8 to 0, or down to -64 with a gain. Lava's is on the other side of
// the ordinary alpha values: 16 + 240 times how visible it is, so 16 to 256.
// Why two sides: a see-through draw over the opaque picture (water, glass, particles) mixes the stored alpha with
// its own, alpha = own + stored * (1 - own). A mark on either side is pulled towards the ordinary range 0 to 1 and
// fades out there, in step with how much the foreground covers; it can never cross over into the other mark's
// range. (Both marks on the negative side did: lava behind half-opaque glass read as an ordinary light at full
// strength.) The gap from 1 to 16 keeps stacked additive draws, which push alpha up by at most 1 each, from
// reading as lava.
bool isLava(vec4 c) {
    return c.a > 16.0;
}
bool isSource(vec4 c) {
    return c.a < -0.015625 || c.a > 16.0;
}
float sourceWeight(vec4 c) {
    // A light's weight is 1 at most, except where the terrain wrote a gain with it: a candle or a sea pickle in
    // dim light glows by its own colour, so its mark asks for up to 8 times what the dim picture holds.
    return c.a > 16.0 ? clamp((c.a - 16.0) / 240.0, 0.0, 1.0) : clamp(-c.a * 0.125, 0.0, 8.0);
}
// How far the surface at a pixel is from the camera, in blocks.
float viewDistance(ivec2 p, ivec2 size) {
    float z = texelFetch(DepthSampler, p, 0).r;
    vec2 ndc = (vec2(p) + vec2(0.5)) / vec2(size) * 2.0 - 1.0;
    vec4 clip = vec4(ndc, mix(z * 2.0 - 1.0, z, BloomParams.z), 1.0);
    vec3 v = vec3(dot(InvProjection0, clip), dot(InvProjection1, clip), dot(InvProjection2, clip));
    float w = dot(InvProjection3, clip);
    return length(v) / max(abs(w), 1e-8);
}
// Keep full glow until 56 blocks, smoothly exchange it for bokeh over the next 16.
float nearWeightAt(float d) {
    return 1.0 - smoothstep(56.0, 72.0, d);
}
// The sun and the moon are drawn without depth, so their pixels still hold the value the depth picture was cleared
// to, at one end of the range. Nothing of the world is ever exactly there. A mark at such a pixel is the sky's, and
// distance means nothing for it: it gets the wide glow, and never the dot of a far light.
bool atSky(ivec2 p) {
    float z = texelFetch(DepthSampler, p, 0).r;
    return z <= 0.0 || z >= 1.0;
}
float nearWeight(ivec2 p, ivec2 size) {
    return atSky(p) ? 1.0 : nearWeightAt(viewDistance(p, size));
}
// Far lights grow brighter with distance, so that a light a few pixels wide stays a clear dot:
// nothing up to 72 blocks, the full boost from 260 blocks on.
float farRamp(float d) {
    return clamp((d - 72.0) / 188.0, 0.0, 1.0);
}
vec3 energy(vec4 c) {
    // All operations are in the float world image's own RGB color space.
    // Avoid a large bloom contribution from dark pixels of a material mask.
    // Bounded: the float picture can hold values far above 1, and the sum of the blur levels is stored in a
    // half-float picture before the limit in the resolve.
    vec3 e = clamp(c.rgb, vec3(0.0), vec3(16.0)) * sourceWeight(c);
    // Lava's own picture is left alone. Its glow is made a deeper orange instead: laid back over the lava, a glow
    // of lava's own colour would turn it yellow (red is already full there, so only green and blue could rise).
    if (isLava(c)) e *= vec3(1.0, 0.62, 0.40);
    return e;
}
#endif
