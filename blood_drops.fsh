#version 150

in vec2 corner;
in float shade;

uniform vec3 Tint;
uniform float Alpha;

out vec4 fragColor;

void main() {
    float d = dot(corner, corner);
    if (d > 1.0) discard;
    fragColor = vec4(Tint * shade * (1.15 - d * 0.5), Alpha);
}
