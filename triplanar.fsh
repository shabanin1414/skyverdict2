#version 150

in vec4 tint;
in vec3 local;
in vec3 axis;

uniform sampler2D Sampler0;
uniform vec4 Sprite; // u0, v0, u1, v1 inside the block atlas

out vec4 fragColor;

vec3 tile(vec2 p) {
    return textureLod(Sampler0, mix(Sprite.xy, Sprite.zw, fract(p)), 0.0).rgb;
}

void main() {
    vec3 w = pow(abs(axis), vec3(4.0));
    w /= max(w.x + w.y + w.z, 0.0001);
    vec3 color = tile(local.zy) * w.x + tile(local.xz) * w.y + tile(local.xy) * w.z;
    fragColor = vec4(color * tint.rgb, 1.0);
}
