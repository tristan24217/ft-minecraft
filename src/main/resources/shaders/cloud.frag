#version 330 core

in float vShade;
in vec3 vViewPos;

uniform vec3 uColor;
uniform vec3 uFogColor;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uAlpha;

out vec4 fragColor;

void main() {
    // Au loin, les nuages prennent la couleur de l'horizon et deviennent transparents
    float fade = smoothstep(uFadeStart, uFadeEnd, length(vViewPos.xz));
    vec3 color = mix(uColor * vShade, uFogColor, fade * 0.7);
    fragColor = vec4(color, uAlpha * (1.0 - fade));
}
