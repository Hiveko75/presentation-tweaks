// Presentation Tweaks: the halo of the sun and the moon (SkyHalo.java). A light that depends on the angle to the sun
// alone, over the finished picture: the sky and the clouds in front of it brighten together.
layout(std140) uniform SkyHalo {
    vec4 HaloRay;       // the direction the middle of the picture looks in; w: 1 when there is a halo in this frame
    vec4 HaloRayAcross; // what is added to it for one half of the picture's width
    vec4 HaloRayUp;     // and for one half of its height
    vec4 HaloSun;       // the direction of the sun
    vec4 HaloSunLight;  // how much of the way to white the sun's goes right at the sun
    vec4 HaloMoon;
    vec4 HaloMoonLight;
};

// The squared length between two directions stands in for the squared angle, which saves the inverse cosine. Half of
// the light is left at 7 degrees, a tenth at 19, and the last of it ends smoothly at 45.
vec3 haloOf(vec3 ray, vec3 body, vec3 light) {
    vec3 apart = ray - body;
    float q = dot(apart, apart);
    float rim = max(1.0 - q / 0.5858, 0.0);
    return light * (pow(1.0 + q / 0.0195, -1.25) * rim * rim);
}

vec3 withHalo(vec3 color, vec2 uv) {
    if (HaloRay.w < 0.5) {
        return color;
    }
    vec2 at = uv * 2.0 - 1.0;
    vec3 ray = normalize(HaloRay.xyz + HaloRayAcross.xyz * at.x + HaloRayUp.xyz * at.y);
    // The sun's only fills what a colour still lacks to white, so a bright sky cannot burn out around it.
    vec3 sun = haloOf(ray, HaloSun.xyz, HaloSunLight.rgb) * max(1.0 - color, 0.0);
    return color + sun + haloOf(ray, HaloMoon.xyz, HaloMoonLight.rgb);
}
