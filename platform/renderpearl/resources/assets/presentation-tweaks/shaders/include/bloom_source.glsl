#ifndef PT_BLOOM_SOURCE
#define PT_BLOOM_SOURCE
uniform sampler2D DepthSampler;
layout(std140) uniform BloomConfig {
    vec4 BloomParams; // brightness (0 to 1), FXAA enabled, device depth is zero-to-one, width of the glow (0 to 1)
    vec4 InvProjection0;
    vec4 InvProjection1;
    vec4 InvProjection2;
    vec4 InvProjection3;
};

// Only the negative alpha written by the dedicated opaque terrain pipeline emits.
// Normal bright materials, UI, sky and ordinary fullbright lighting do not qualify.
// The marker is -8 times how visible the light is (fog, cut-out). Lava has 16 more taken off, so it sits in
// -24 to -16 and the other lights in -8 to 0.
bool isLava(vec4 c) {
    return c.a < -12.0;
}
float sourceWeight(vec4 c) {
    float a = c.a < -12.0 ? c.a + 16.0 : c.a;
    return clamp(-a * 0.125, 0.0, 1.0);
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
float nearWeight(ivec2 p, ivec2 size) {
    return nearWeightAt(viewDistance(p, size));
}
// Far lights grow brighter with distance, so that a light a few pixels wide stays a clear dot:
// nothing up to 72 blocks, the full boost from 260 blocks on.
float farRamp(float d) {
    return clamp((d - 72.0) / 188.0, 0.0, 1.0);
}
vec3 energy(vec4 c) {
    // All operations are in the float world image's own RGB color space.
    // Avoid a large bloom contribution from dark pixels of a material mask.
    vec3 e = max(c.rgb, vec3(0.0)) * sourceWeight(c);
    // Lava's own picture is left alone. Its glow is made a deeper orange instead: laid back over the lava, a glow
    // of lava's own colour would turn it yellow (red is already full there, so only green and blue could rise).
    if (isLava(c)) e *= vec3(1.0, 0.62, 0.40);
    return e;
}
#endif
