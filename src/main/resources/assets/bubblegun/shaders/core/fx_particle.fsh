#version 150

// Effect particles. params: x = material (0 additive, 1 emissive, 2 iridescent, 3 translucent, 4 shield),
// y = glow * 100, z = film thickness in nanometres, w = shimmer speed * 100 (for shields: how far through its life
// it is * 1000). vertexSeed (-1..1) varies each bubble's swirl; vertexAim is where a shield's ripple starts (view
// space; zero for none).
// FxPass 0 draws the scene, 1 draws only the glow into the bloom buffer (additive, one-one).

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FxTime;
uniform float FxPass;

in vec4 vertexColor;
in vec2 texCoord;
in float vertexSeed;
in vec3 vertexAim;
flat in ivec4 params;

out vec4 fragColor;

const int MATERIAL_EMISSIVE = 1;
const int MATERIAL_IRIDESCENT = 2;
const int MATERIAL_SHELL = 4;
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

// Reflected colour of a soap film of the given thickness (nm) seen at the given angle (cosine): the three
// wavelengths interfere differently, which is where the rainbow comes from.
vec3 thinFilm(float thickness, float cosView) {
    float sinInside = (1.0 - cosView * cosView) / (FILM_INDEX * FILM_INDEX);
    float cosInside = sqrt(max(0.0, 1.0 - sinInside));
    float path = 2.0 * FILM_INDEX * thickness * cosInside;
    vec3 wavelength = vec3(650.0, 532.0, 450.0);
    return 0.5 - 0.5 * cos(TAU * path / wavelength);
}

vec4 bubble() {
    vec2 point = texCoord * 2.0 - 1.0;
    float radiusSquared = dot(point, point);
    if (radiusSquared > 1.0) {
        discard;
    }
    float radius = sqrt(radiusSquared);
    float cosView = sqrt(1.0 - radiusSquared);
    float fresnel = 0.04 + 0.96 * pow(1.0 - cosView, 5.0);
    float shimmer = float(params.w) / 100.0;
    float time = FxTime * shimmer;
    float swirl = valueNoise(point * 2.2 + vec2(vertexSeed * 17.0 + time * 0.31, time * 0.23))
            + 0.5 * valueNoise(point * 4.7 - vec2(time * 0.41, vertexSeed * 9.0));
    float up = -point.y;
    // Films drain: thinner at the top, thicker below, swirling as it flows.
    float thickness = float(params.z) * (0.62 + 0.36 * swirl) * (1.0 - 0.32 * up);
    vec3 film = thinFilm(thickness, cosView);
    float highlight = smoothstep(0.22, 0.0, length(point - vec2(-0.38, -0.42)))
            + 0.45 * smoothstep(0.12, 0.0, length(point - vec2(0.42, 0.5)));
    float rim = smoothstep(0.7, 1.0, radius);
    float edge = smoothstep(1.0, 0.94, radius);
    vec3 color = film * (0.45 + 1.1 * fresnel + 0.5 * rim) * vertexColor.rgb + vec3(highlight);
    float alpha = clamp(0.05 + 0.8 * fresnel + 0.35 * rim + highlight, 0.0, 1.0);
    return vec4(color, alpha * edge * vertexColor.a);
}

vec4 shell() {
    vec2 point = texCoord * 2.0 - 1.0;
    float radiusSquared = dot(point, point);
    if (radiusSquared > 1.0) {
        discard;
    }
    float cosView = sqrt(1.0 - radiusSquared);
    vec3 normal = vec3(point.x, -point.y, cosView);
    float fresnel = pow(1.0 - cosView, 3.0);
    float progress = clamp(float(params.w) / 1000.0, 0.0, 1.0);
    float ripple = 0.0;
    if (dot(vertexAim, vertexAim) > 0.25) {
        float angle = acos(clamp(dot(normal, normalize(vertexAim)), -1.0, 1.0));
        float front = progress * 2.6;
        float ring = exp(-pow((angle - front) * 5.0, 2.0)) + 0.5 * exp(-pow((angle - front * 0.6) * 7.0, 2.0));
        float strike = exp(-angle * 4.0) * (1.0 - progress);
        ripple = (ring * (1.0 - progress) + strike) * (0.75 + 0.25 * sin(angle * 22.0 - progress * 30.0));
    }
    float cells = valueNoise(point * 6.0 + vec2(vertexSeed * 11.0, FxTime * 0.4));
    vec3 film = thinFilm(float(params.z) * (0.8 + 0.35 * cells), cosView);
    vec3 color = film * (0.45 + 1.4 * fresnel) + vertexColor.rgb * ripple * 1.4;
    float edge = smoothstep(1.0, 0.97, sqrt(radiusSquared));
    float alpha = clamp(0.05 + 0.7 * fresnel + 0.9 * ripple, 0.0, 1.0) * edge * vertexColor.a;
    return vec4(color, alpha);
}

void main() {
    int material = params.x;
    float glow = float(params.y) / 100.0;
    vec4 color;
    if (material == MATERIAL_SHELL) {
        color = shell();
    } else if (material == MATERIAL_IRIDESCENT) {
        color = bubble();
    } else {
        color = texture(Sampler0, texCoord) * vertexColor;
    }
    color *= ColorModulator;
    if (color.a < 0.004) {
        discard;
    }
    if (FxPass > 0.5) {
        // Bloom: premultiplied light, added up.
        fragColor = vec4(color.rgb * color.a * glow, 1.0);
        return;
    }
    if (material == MATERIAL_EMISSIVE) {
        color.rgb = min(color.rgb * max(glow, 1.0), vec3(1.0));
    }
    fragColor = color;
}
