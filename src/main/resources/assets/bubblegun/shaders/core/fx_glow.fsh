#version 150

// Bloom for model surfaces: what glows (emissive parts, energy channels with their running waves) drawn as
// light into the bloom buffer, added up. Fades into fog like the surface itself.

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FxTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec4 vertexColor;
in vec4 lightColor;
in vec2 texCoord;
in vec3 viewPosition;
in vec3 viewNormal;
in float flowPhase;
in float vertexDistance;
flat in int flowing;

out vec4 fragColor;

const float FILM_INDEX = 1.33;
const float TAU = 6.2831853;

float hash(vec2 cell) {
    return fract(sin(dot(cell, vec2(127.1, 311.7))) * 43758.5453);
}

float valueNoise(vec2 point) {
    vec2 cell = floor(point);
    vec2 local = fract(point);
    vec2 blend = local * local * (3.0 - 2.0 * local);
    float bottom = mix(hash(cell), hash(cell + vec2(1.0, 0.0)), blend.x);
    float top = mix(hash(cell + vec2(0.0, 1.0)), hash(cell + vec2(1.0, 1.0)), blend.x);
    return mix(bottom, top, blend.y);
}

// Reflected colour of a soap film of the given thickness (nm) seen at the given angle (cosine).
vec3 thinFilm(float thickness, float cosView) {
    float sinInside = (1.0 - cosView * cosView) / (FILM_INDEX * FILM_INDEX);
    float cosInside = sqrt(max(0.0, 1.0 - sinInside));
    float path = 2.0 * FILM_INDEX * thickness * cosInside;
    return 0.5 - 0.5 * cos(TAU * path / vec3(650.0, 532.0, 450.0));
}

vec4 fogged(vec4 color, float depthFromEye, float start, float end, vec4 fogColor) {
    if (depthFromEye <= start || end <= start) {
        return color;
    }
    float amount = clamp((depthFromEye - start) / (end - start), 0.0, 1.0) * fogColor.a;
    return vec4(mix(color.rgb, fogColor.rgb, amount), color.a);
}

void main() {
    vec4 base = texture(Sampler0, texCoord);
    if (base.a < 0.02) {
        discard;
    }
    float wave = 0.0;
    if (flowing == 1) {
        float phase = flowPhase * 0.11 - FxTime * 2.2;
        wave = pow(0.5 + 0.5 * sin(phase), 8.0) + 0.35 * pow(0.5 + 0.5 * sin(phase * 0.37 + 1.7), 4.0);
    }
    float fade = 1.0;
    if (FogEnd > FogStart && vertexDistance > FogStart) {
        fade = 1.0 - clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0);
    }
    vec3 light = base.rgb * vertexColor.rgb * base.a * (0.55 + 1.1 * wave) * fade;
    fragColor = vec4(light * ColorModulator.rgb * ColorModulator.a, 1.0);
}
