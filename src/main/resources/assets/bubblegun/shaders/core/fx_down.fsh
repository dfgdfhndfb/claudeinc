#version 150

// Bloom: halves the picture with a soft five-tap filter (dual filter downsample).

uniform sampler2D Sampler0;
uniform vec2 TexelSize;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 halfTexel = TexelSize * 0.5;
    vec4 sum = texture(Sampler0, texCoord) * 4.0;
    sum += texture(Sampler0, texCoord - halfTexel);
    sum += texture(Sampler0, texCoord + halfTexel);
    sum += texture(Sampler0, texCoord + vec2(halfTexel.x, -halfTexel.y));
    sum += texture(Sampler0, texCoord - vec2(halfTexel.x, -halfTexel.y));
    fragColor = sum / 8.0;
}
