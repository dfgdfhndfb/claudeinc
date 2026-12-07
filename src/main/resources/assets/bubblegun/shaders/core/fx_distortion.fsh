#version 150

// Writes how far to push the picture at each pixel into the distortion buffer, which the final pass reads.
// The push is split into four non-negative channels (+x, -x, +y, -y) so shapes that overlap add up under one-one
// blending. params: x = strength * 10000 (share of the shape's own radius), y = shape (0 sphere, 1 cylinder,
// 2 ring, 3 ring wave), z = the band's centre * 1000 and w = its half width * 1000 (both as shares of the quad's
// half size). vertexColor.r is the noise amount.

uniform float FxTime;
uniform vec2 ScreenSize;

in vec4 vertexColor;
in vec2 texCoord;
in float vertexSeed;
in vec3 vertexAim;
flat in ivec4 params;

out vec4 fragColor;

const int SHAPE_SPHERE = 0;
const int SHAPE_CYLINDER = 1;
const float PI = 3.14159265;
// Must match FxPostProcessor.MAX_OFFSET: the largest push stored, as a share of the screen.
const float MAX_OFFSET = 0.08;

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

void main() {
    vec2 point = texCoord * 2.0 - 1.0;
    float strength = float(params.x) / 10000.0;
    int shape = params.y;
    float noiseAmount = vertexColor.r;
    float radial = length(point);
    vec2 direction;
    float amount;
    if (shape == SHAPE_CYLINDER) {
        float across = 1.0 - abs(point.x);
        float along = smoothstep(1.0, 0.55, abs(point.y));
        float ripple = sin(point.y * 9.0 - FxTime * 5.0 + valueNoise(point * 3.0 + FxTime) * 4.0);
        direction = vec2(1.0, 0.0);
        amount = strength * across * along * ripple;
    } else {
        if (radial >= 1.0 || radial < 1.0e-4) {
            discard;
        }
        direction = point / radial;
        if (shape == SHAPE_SPHERE) {
            // A lens: pushes outward most halfway out, nothing at the middle or the rim.
            amount = strength * sin(radial * PI) * smoothstep(1.0, 0.75, radial);
        } else {
            float centre = float(params.z) / 1000.0;
            float halfWidth = max(float(params.w) / 1000.0, 1.0e-3);
            float band = (radial - centre) / halfWidth;
            if (abs(band) >= 1.0) {
                discard;
            }
            // A refracting shell: outward on its outer side, inward on its inner side.
            amount = strength * sin(band * PI) * (1.0 - band * band);
        }
    }
    if (noiseAmount > 0.0) {
        float wobble = valueNoise(point * 4.0 + vec2(FxTime * 1.7, vertexSeed * 23.0));
        amount *= mix(1.0, 0.3 + 1.4 * wobble, noiseAmount);
    }
    // From the shape's own coordinates to screen pixels: invert how they change from pixel to pixel.
    mat2 perPixel = mat2(dFdx(point), dFdy(point));
    float determinantValue = perPixel[0][0] * perPixel[1][1] - perPixel[1][0] * perPixel[0][1];
    if (abs(determinantValue) < 1.0e-12) {
        discard;
    }
    mat2 toPixels = mat2(perPixel[1][1], -perPixel[0][1], -perPixel[1][0], perPixel[0][0]) / determinantValue;
    vec2 pixels = toPixels * (direction * amount);
    vec2 offset = pixels / max(ScreenSize, vec2(1.0)) / MAX_OFFSET;
    fragColor = clamp(vec4(offset.x, -offset.x, offset.y, -offset.y), 0.0, 1.0);
}
