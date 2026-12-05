#version 330 core

in vec3 vNormal;
in vec3 vViewPos;

uniform vec3 uColor;
uniform vec3 uLightDirection;
uniform vec3 uLightColor;
uniform vec3 uAmbient;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uHurt;

out vec4 fragColor;

void main() {
    vec3 n = normalize(vNormal);
    float skyView = 0.75 + 0.25 * n.y;
    vec3 light = uAmbient * skyView + uLightColor * max(dot(n, uLightDirection), 0.0);
    vec3 color = mix(uColor, vec3(1.0, 0.15, 0.1), uHurt * 0.6) * light;
    float fog = clamp((length(vViewPos) - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);
    fragColor = vec4(mix(color, uFogColor, fog), 1.0);
}
