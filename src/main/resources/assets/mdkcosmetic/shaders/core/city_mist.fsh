#version 150

uniform sampler2D DepthSampler;
layout(std140) uniform MistSettings {
    mat4 InverseProjection;
    vec2 MistRange;
    vec4 MistColor;
    vec3 WorldUp;
    vec2 SkyLight;
};

in vec2 ScreenUv;
out vec4 fragColor;

void main() {
    float depth = texture(DepthSampler, ScreenUv).r;
    vec4 view = InverseProjection * vec4(ScreenUv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    float distance = depth >= 0.999999 ? MistRange.y : length(view.xyz / view.w);
    vec3 color = MistColor.rgb;
    float opacity = MistColor.a * smoothstep(MistRange.x, MistRange.y, distance);
    if (SkyLight.x > 0.0) {
        // The T4 visor admits skylight. The horizon stays brighter than the abyss and the zenith.
        float elevation = dot(normalize(view.xyz), WorldUp);
        float horizon = 1.0 - smoothstep(0.0, 0.72, abs(elevation));
        vec3 zenith = mix(vec3(0.019, 0.030, 0.079), color * 0.72, SkyLight.y);
        vec3 mist = mix(vec3(0.076, 0.116, 0.212), color * 1.16, SkyLight.y);
        color = mix(zenith, mist, horizon);
        if (depth >= 0.999999) opacity *= 0.74;
    }
    fragColor = vec4(color, opacity);
}
