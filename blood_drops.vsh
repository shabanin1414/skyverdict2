#version 150

in vec3 Position; // start velocity
in vec4 Color;    // three random numbers and particle index 0..1
in vec2 UV0;      // quad corner

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Origin;
uniform vec4 Params; // age in seconds, ground height, share of particles, turn

out vec2 corner;
out float shade;

void main() {
    float c = cos(Params.w), s = sin(Params.w);
    vec3 vel = vec3(c * Position.x - s * Position.z, Position.y, s * Position.x + c * Position.z);
    const float g = 14.0;
    float h = Origin.y - Params.y;
    float hit = (vel.y + sqrt(max(vel.y * vel.y + 2.0 * g * h, 0.0))) / g; // when it reaches the ground
    float t = min(Params.x, hit);
    vec3 pos = Origin + vel * t - vec3(0.0, 0.5 * g * t * t, 0.0);
    float size = 0.018 + Color.r * 0.035;
    vec3 right = vec3(ModelViewMat[0][0], ModelViewMat[1][0], ModelViewMat[2][0]);
    vec3 up = vec3(ModelViewMat[0][1], ModelViewMat[1][1], ModelViewMat[2][1]);
    if (Params.x > hit) { // splat lying on the ground
        right = vec3(1.0, 0.0, 0.0);
        up = vec3(0.0, 0.0, 1.0);
        size *= 1.7;
        pos.y = Params.y + 0.012 + Color.g * 0.012;
    }
    pos += (right * UV0.x + up * UV0.y) * size;
    corner = UV0;
    shade = 0.65 + Color.b * 0.45;
    gl_Position = Color.a > Params.z ? vec4(2.0, 2.0, 2.0, 1.0) : ProjMat * ModelViewMat * vec4(pos, 1.0);
}
