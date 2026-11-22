#version 330 core

in vec2 vUv;
flat in float vLayer;
flat in vec3 vAmbient;
flat in vec3 vDirect;
in vec3 vViewPos;
in vec3 vShadowPos;

uniform sampler2DArray uTextures;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uAlpha;
uniform sampler2DShadow uShadowMap;
uniform float uShadowStrength;
uniform float uShadowTexel;

out vec4 fragColor;

/** Part de la lumière qui arrive jusqu'ici */
float sunVisibility() {
    float edge = max(abs(vShadowPos.x - 0.5), abs(vShadowPos.y - 0.5)) * 2.0f;
    if (uShadowStrength == 0.0 || edge >= 1.0) {
        return 1.0;
    }
    float lit = 0.0;
    lit += texture(uShadowMap, vec3(vShadowPos.xy + vec2(-1.0, -1.0) * uShadowTexel, vShadowPos.z));
    lit += texture(uShadowMap, vec3(vShadowPos.xy + vec2( 1.0, -1.0) * uShadowTexel, vShadowPos.z));
    lit += texture(uShadowMap, vec3(vShadowPos.xy + vec2(-1.0,  1.0) * uShadowTexel, vShadowPos.z));
    lit += texture(uShadowMap, vec3(vShadowPos.xy + vec2( 1.0,  1.0) * uShadowTexel, vShadowPos.z));
    lit *= 0.25;
    // On efface les ombres près du bord
    return mix(1.0, mix(lit, 1.0, smoothstep(0.8, 1.0, edge)), uShadowStrength);
}

void main() {
    vec4 texel = texture(uTextures, vec3(vUv, vLayer));
    if (texel.a < 0.4) {
        discard;
    }
    vec3 light = vAmbient;
    if (dot(vDirect, vDirect) > 0.0) {
        light += vDirect * sunVisibility();
    }
    vec3 color = texel.rgb * light;

    float fog = clamp((length(vViewPos) - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);
    fragColor = vec4(mix(color, uFogColor, fog), uAlpha);
}
