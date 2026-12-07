#version 150

// Bloom: doubles the picture back with a soft eight-tap tent (dual filter upsample), added onto the level below.

uniform sampler2D Sampler0;
uniform vec2 TexelSize;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 halfTexel = TexelSize * 0.5;
    vec4 sum = texture(Sampler0, texCoord + vec2(-halfTexel.x * 2.0, 0.0));
    sum += texture(Sampler0, texCoord + vec2(-halfTexel.x, halfTexel.y)) * 2.0;
    sum += texture(Sampler0, texCoord + vec2(0.0, halfTexel.y * 2.0));
    sum += texture(Sampler0, texCoord + vec2(halfTexel.x, halfTexel.y)) * 2.0;
    sum += texture(Sampler0, texCoord + vec2(halfTexel.x * 2.0, 0.0));
    sum += texture(Sampler0, texCoord + vec2(halfTexel.x, -halfTexel.y)) * 2.0;
    sum += texture(Sampler0, texCoord + vec2(0.0, -halfTexel.y * 2.0));
    sum += texture(Sampler0, texCoord + vec2(-halfTexel.x, -halfTexel.y)) * 2.0;
    fragColor = sum / 12.0;
}
