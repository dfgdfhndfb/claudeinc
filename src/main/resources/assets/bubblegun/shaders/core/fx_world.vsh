#version 150

// Shared by the effect particles and the distortion shapes: world geometry in the entity vertex format, with the
// per-vertex material settings carried in the overlay (UV1) and light (UV2) slots; Normal carries a random number
// (x) or, for shields, the view-space direction their ripple starts from.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vertexColor;
out vec2 texCoord;
out float vertexSeed;
out vec3 vertexAim;
flat out ivec4 params;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color;
    texCoord = UV0;
    vertexSeed = Normal.x;
    vertexAim = Normal;
    params = ivec4(UV1, UV2);
}
