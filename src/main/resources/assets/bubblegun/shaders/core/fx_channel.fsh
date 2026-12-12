#version 150

// Energy channels: glowing at full brightness, with waves of brighter light running up them (when the
// vertices' flow flag is set; the flow phase rides in place of the light). The texture holds the channel's
// colour and where it glows.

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
    vec3 color = min(base.rgb * vertexColor.rgb * (0.8 + 0.9 * wave) + vec3(0.35 * wave), vec3(1.0));
    vec4 lit = vec4(color, base.a) * ColorModulator;
    fragColor = fogged(lit, vertexDistance, FogStart, FogEnd, FogColor);
}
