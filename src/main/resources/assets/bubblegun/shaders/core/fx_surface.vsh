#version 150

// Model surfaces drawn with BubbleFX materials (armour crystals, pearl, energy channels): the entity vertex
// format, lit like the game's entities (two directional lights plus the light map). UV1 carries a flag (1: the
// channel flows) and, on channel and glow surfaces, UV2.x carries the flow phase instead of light.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out vec4 vertexColor;
out vec4 lightColor;
out vec2 texCoord;
out vec3 viewPosition;
out vec3 viewNormal;
out float flowPhase;
out float vertexDistance;
flat out int flowing;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    viewPosition = view.xyz;
    viewNormal = mat3(ModelViewMat) * Normal;
    float diffuse = max(0.0, dot(Light0_Direction, Normal)) + max(0.0, dot(Light1_Direction, Normal));
    vertexColor = vec4(Color.rgb * min(1.0, diffuse * 0.6 + 0.4), Color.a);
    lightColor = texelFetch(Sampler2, clamp(UV2 / 16, ivec2(0), ivec2(15)), 0);
    texCoord = UV0;
    flowPhase = float(UV2.x);
    flowing = UV1.x;
    vertexDistance = length(Position);
}
