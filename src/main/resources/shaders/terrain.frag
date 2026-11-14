#version 330 core

in vec3 vNormal;
in vec3 vColor;
in vec3 vWorldPos;

uniform vec3 uSunDirection;
uniform vec3 uCameraPos;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;

out vec4 fragColor;

void main() {
    float diffuse = max(dot(normalize(vNormal), uSunDirection), 0.0);
    vec3 lit = vColor * (0.45 + 0.55 * diffuse);

    float dist = length(vWorldPos - uCameraPos);
    float fog = clamp((dist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);

    fragColor = vec4(mix(lit, uFogColor, fog), 1.0);
}
