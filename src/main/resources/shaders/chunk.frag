#version 330 core

in vec2 vUv;
flat in float vLayer;
flat in float vLight;
in vec3 vViewPos;

uniform sampler2DArray uTextures;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;

out vec4 fragColor;

void main() {
    vec3 color = texture(uTextures, vec3(vUv, vLayer)).rgb * vLight;

    float fog = clamp((length(vViewPos) - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);
    fragColor = vec4(mix(color, uFogColor, fog), 1.0);
}
