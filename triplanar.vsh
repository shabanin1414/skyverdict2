#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1; // place inside the broken block, x and y
in ivec2 UV2; // place inside the broken block, z
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 tint;
out vec3 local;
out vec3 axis;

void main() {
    tint = Color;
    local = vec3(float(UV1.x), float(UV1.y), float(UV2.x)) / 512.0;
    axis = Normal;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
