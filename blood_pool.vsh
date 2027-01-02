#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Center;
uniform vec4 Params; // radius, time, waves on, alpha

out vec3 worldPos; // relative to the camera
out vec3 normal;
out float edge;

// One Gerstner wave: points move sideways towards crests and up
void wave(vec2 dir, float amp, float len, float speed, vec2 p, inout vec3 offset, inout vec3 n) {
    float k = 6.28318 / len;
    float f = k * dot(dir, p) - speed * Params.y;
    offset.xz += 0.7 * amp * dir * cos(f);
    offset.y += amp * sin(f);
    n.xz -= dir * k * amp * cos(f);
    n.y -= 0.7 * k * amp * sin(f);
}

void main() {
    vec2 p = Position.xz * Params.x;
    edge = length(Position.xz);
    float k = clamp(1.0 - edge, 0.0, 1.0) * Params.z; // the rim stays still
    vec3 offset = vec3(0.0);
    vec3 n = vec3(0.0, 1.0, 0.0);
    wave(normalize(vec2(1.0, 0.35)), 0.020 * k, 0.90, 3.0, p, offset, n);
    wave(normalize(vec2(-0.4, 1.0)), 0.013 * k, 0.55, 4.2, p, offset, n);
    wave(normalize(vec2(-1.0, -0.6)), 0.008 * k, 0.33, 5.5, p, offset, n);
    worldPos = Center + vec3(p.x, 0.015 + k * 0.045, p.y) + offset;
    normal = n;
    gl_Position = ProjMat * ModelViewMat * vec4(worldPos, 1.0);
}
