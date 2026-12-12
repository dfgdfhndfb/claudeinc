#version 150

// Sphere bones of models (soap bubbles): a disc facing the camera, its UV running 0..1 across it. Color is the
// liquid's tint and density, UV1.x the film's thickness in nanometres, UV2 the light where it is.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 liquidColor;
out vec4 lightColor;
out vec2 texCoord;
out float vertexDistance;
flat out float film;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    liquidColor = Color;
    lightColor = texelFetch(Sampler2, clamp(UV2 / 16, ivec2(0), ivec2(15)), 0);
    texCoord = UV0;
    vertexDistance = length(Position);
    film = float(UV1.x);
}
