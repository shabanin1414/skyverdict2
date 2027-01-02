#version 150

in vec3 worldPos;
in vec3 normal;
in float edge;

uniform vec4 Params;
uniform float Fresnel;
uniform vec3 Tint;
uniform vec3 Sky;

out vec4 fragColor;

void main() {
    if (edge > 1.0) discard;
    vec3 n = normalize(normal);
    vec3 v = normalize(-worldPos);
    vec3 sun = normalize(vec3(0.35, 0.85, 0.25));
    vec3 color = Tint * (0.55 + 0.55 * max(dot(n, sun), 0.0));
    if (Fresnel > 0.5) {
        // Schlick: grazing angles reflect the sky
        float f = 0.03 + 0.97 * pow(1.0 - max(dot(n, v), 0.0), 5.0);
        color = mix(color, Sky, clamp(f, 0.0, 0.75));
    }
    color += Sky * pow(max(dot(reflect(-sun, n), v), 0.0), 60.0) * 0.8;
    fragColor = vec4(color, Params.w * (1.0 - smoothstep(0.88, 1.0, edge)));
}
