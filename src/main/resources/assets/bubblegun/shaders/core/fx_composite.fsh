#version 150

// The final pass: the scene pushed by the distortion buffer, plus the bloom, plus the colour split and darkened
// edges of screen pulses. Sampler0 is a copy of the scene, Sampler1 the blurred glow, Sampler2 the distortion.

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform float BloomStrength;
uniform float DistortionScale;
uniform float Aberration;
uniform float Vignette;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 push = texture(Sampler2, texCoord);
    vec2 offset = vec2(push.r - push.g, push.b - push.a) * DistortionScale;
    vec2 uv = clamp(texCoord + offset, vec2(0.0), vec2(1.0));
    vec3 color;
    if (Aberration > 0.0) {
        vec2 split = (texCoord - 0.5) * Aberration * 0.02;
        color = vec3(texture(Sampler0, clamp(uv + split, vec2(0.0), vec2(1.0))).r, texture(Sampler0, uv).g,
                texture(Sampler0, clamp(uv - split, vec2(0.0), vec2(1.0))).b);
    } else {
        color = texture(Sampler0, uv).rgb;
    }
    if (BloomStrength > 0.0) {
        color += texture(Sampler1, uv).rgb * BloomStrength;
    }
    if (Vignette > 0.0) {
        float edge = smoothstep(0.3, 0.85, length(texCoord - 0.5) * 1.25);
        color *= 1.0 - Vignette * edge;
    }
    fragColor = vec4(color, 1.0);
}
