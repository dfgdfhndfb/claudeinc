#version 150

// A soap bubble as a sphere: the film's colours run with the angle of view and drift with time (thinner at the
// top, where it drains), bright at the rim with a window glint; inside, tinted liquid swirls slowly, denser and
// darker towards the middle.

uniform vec4 ColorModulator;
uniform float FxTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec4 liquidColor;
in vec4 lightColor;
in vec2 texCoord;
in float vertexDistance;
flat in float film;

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

vec3 thinFilm(float thickness, float cosView) {
    float sinInside = (1.0 - cosView * cosView) / (FILM_INDEX * FILM_INDEX);
    float cosInside = sqrt(max(0.0, 1.0 - sinInside));
    float path = 2.0 * FILM_INDEX * thickness * cosInside;
    return 0.5 - 0.5 * cos(TAU * path / vec3(650.0, 532.0, 450.0));
}

void main() {
    vec2 point = texCoord * 2.0 - 1.0;
    float radiusSquared = dot(point, point);
    if (radiusSquared > 1.0) {
        discard;
    }
    float radius = sqrt(radiusSquared);
    float cosView = sqrt(1.0 - radiusSquared);
    float up = -point.y;
    float fresnel = 0.04 + 0.96 * pow(1.0 - cosView, 5.0);
    float swirl = valueNoise(point * 2.0 + vec2(FxTime * 0.13, FxTime * 0.09))
            + 0.5 * valueNoise(point * 4.3 - vec2(FxTime * 0.21, -FxTime * 0.07));
    float thickness = film * (0.6 + 0.34 * swirl) * (1.0 - 0.3 * up);
    vec3 filmColor = thinFilm(thickness, cosView);
    // The liquid: a slowly turning swirl, denser towards the middle (more of it to look through).
    float turn = FxTime * 0.35;
    vec2 swirled = mat2(cos(turn), -sin(turn), sin(turn), cos(turn)) * point;
    float eddies = valueNoise(swirled * 3.1 + vec2(0.0, FxTime * 0.25));
    float depth = cosView * (0.65 + 0.35 * eddies);
    float density = liquidColor.a * depth * depth;
    vec3 liquid = liquidColor.rgb * (0.45 + 0.55 * (1.0 - depth)) * (0.8 + 0.4 * eddies);
    float glint = smoothstep(0.24, 0.0, length(point - vec2(-0.36, -0.42)))
            + 0.5 * smoothstep(0.11, 0.0, length(point - vec2(0.44, 0.5)));
    float rim = smoothstep(0.72, 1.0, radius);
    float edge = smoothstep(1.0, 0.95, radius);
    vec3 surface = filmColor * (0.5 + 1.2 * fresnel + 0.45 * rim);
    float surfaceAlpha = clamp(0.04 + 0.85 * fresnel + 0.35 * rim, 0.0, 1.0);
    vec3 color = mix(liquid, surface, surfaceAlpha) * lightColor.rgb + vec3(glint);
    float alpha = clamp(density + surfaceAlpha * (1.0 - density) + glint, 0.0, 1.0) * edge;
    vec4 result = vec4(color, alpha) * ColorModulator;
    if (FogEnd > FogStart && vertexDistance > FogStart) {
        float amount = clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0) * FogColor.a;
        result.rgb = mix(result.rgb, FogColor.rgb, amount);
    }
    fragColor = result;
}
