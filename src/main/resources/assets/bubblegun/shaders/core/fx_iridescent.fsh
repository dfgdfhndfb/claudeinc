#version 150

// Crystal and soap-film surfaces: the texture is what lies inside (its alpha how dense, painted darker and
// denser towards the middle), and over it a thin film whose colours run with the angle of view and with time.
// Looking straight through shows more of the inside; at grazing angles the film's reflection takes over.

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
    vec4 inside = texture(Sampler0, texCoord);
    if (inside.a < 0.02) {
        discard;
    }
    vec3 normal = normalize(viewNormal);
    vec3 toEye = normalize(-viewPosition);
    if (dot(normal, toEye) < 0.0) {
        normal = -normal;
    }
    float cosView = clamp(dot(normal, toEye), 0.0, 1.0);
    float fresnel = 0.04 + 0.96 * pow(1.0 - cosView, 5.0);
    vec2 drift = texCoord * vec2(9.0, 8.0) + normal.xy * 1.3;
    float swirl = valueNoise(drift + vec2(FxTime * 0.21, -FxTime * 0.17))
            + 0.5 * valueNoise(drift * 2.3 - vec2(FxTime * 0.33, FxTime * 0.11));
    vec3 film = thinFilm(260.0 + 230.0 * swirl, cosView);
    // Light passing through more of the inside at steep angles: a little denser, a little darker.
    float depth = clamp(inside.a * (1.0 + 0.6 * (1.0 - cosView)), 0.0, 1.0);
    vec3 body = inside.rgb * vertexColor.rgb * (1.0 - 0.35 * depth);
    vec3 halfway = normalize(toEye + normalize(vec3(0.35, 0.75, 0.55)));
    float glint = pow(max(dot(normal, halfway), 0.0), 60.0) * 1.4;
    // The film tints towards the crystal's own colour, so crystals keep their hue and only shimmer.
    vec3 hue = inside.rgb / max(max(inside.r, max(inside.g, inside.b)), 0.05);
    vec3 sheen = mix(film, film * hue, 0.55) * 1.2;
    vec3 color = mix(body, sheen, clamp(fresnel * 0.9 + 0.08, 0.0, 0.6)) + vec3(glint);
    float alpha = clamp(depth * 0.8 + fresnel * 0.55 + glint, 0.0, 1.0) * vertexColor.a;
    vec4 lit = vec4(color * lightColor.rgb, alpha) * ColorModulator;
    fragColor = fogged(lit, vertexDistance, FogStart, FogEnd, FogColor);
}
