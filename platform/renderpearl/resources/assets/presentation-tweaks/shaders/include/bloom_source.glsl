#ifndef PT_BLOOM_SOURCE
#define PT_BLOOM_SOURCE
uniform sampler2D DepthSampler;
layout(std140) uniform BloomConfig {
    vec4 BloomParams; // strength, FXAA enabled, device depth is zero-to-one, reserved
    vec4 InvProjection0;
    vec4 InvProjection1;
    vec4 InvProjection2;
    vec4 InvProjection3;
};

// Only the negative alpha written by the dedicated opaque terrain pipeline emits.
// Normal bright materials, UI, sky and ordinary fullbright lighting do not qualify.
float sourceWeight(vec4 c) {
    return clamp(-c.a * 0.125, 0.0, 1.0);
}
float nearWeight(ivec2 p, ivec2 size) {
    float z = texelFetch(DepthSampler, p, 0).r;
    vec2 ndc = (vec2(p) + vec2(0.5)) / vec2(size) * 2.0 - 1.0;
    vec4 clip = vec4(ndc, mix(z * 2.0 - 1.0, z, BloomParams.z), 1.0);
    vec3 v = vec3(dot(InvProjection0, clip), dot(InvProjection1, clip), dot(InvProjection2, clip));
    float w = dot(InvProjection3, clip);
    float d = length(v) / max(abs(w), 1e-8);
    // Keep full glow until 56 blocks, smoothly exchange it for bokeh over the next 16.
    return 1.0 - smoothstep(56.0, 72.0, d);
}
vec3 energy(vec4 c) {
    // All operations are in the float world image's own RGB color space.
    // Avoid a large bloom contribution from dark pixels of a material mask.
    return max(c.rgb, vec3(0.0)) * sourceWeight(c);
}
#endif
