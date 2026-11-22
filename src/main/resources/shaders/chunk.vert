#version 330 core

layout(location = 0) in int aData;

uniform mat4 uViewProjection;
uniform vec3 uChunkOffset;
uniform vec3 uLightDirection;
uniform vec3 uLightColor;
uniform vec3 uAmbient;
uniform mat4 uShadowMatrix;

out vec2 vUv;
flat out float vLayer;
flat out vec3 vAmbient; // lumière du ciel
flat out vec3 vDirect; // lumière du soleil
out vec3 vViewPos;
out vec3 vShadowPos;

const vec2 UVS[4] = vec2[4](vec2(0.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 1.0), vec2(0.0, 1.0));

// Normales des faces.
const vec3 NORMALS[6] = vec3[6](vec3(1, 0, 0), vec3(-1, 0, 0), vec3(0, 1, 0), vec3(0, -1, 0),
                                vec3(0, 0, 1), vec3(0, 0, -1));
const float SKY_VIEW[8] = float[8](0.80, 0.80, 1.00, 0.50, 0.80, 0.80, 0.90, 0.90);

void main() {
    uint d = uint(aData);
    vec3 local = vec3(float(d & 31u), float((d >> 5) & 511u), float((d >> 14) & 31u));
    uint face = (d >> 19) & 7u;
    uint corner = (d >> 22) & 3u;

    vec2 uv = UVS[corner];
    vUv = vec2(uv.x, 1.0 - uv.y);
    vLayer = float((d >> 24) & 127u);
    local.y -= float(d >> 31) * 0.125;
    // Lumière diffuse de Lambert
    float direct = face < 6u ? max(dot(NORMALS[face], uLightDirection), 0.0) : 0.65;
    vAmbient = uAmbient * SKY_VIEW[face];
    vDirect = uLightColor * direct;

    vViewPos = local + uChunkOffset;
    vec3 normal = face < 6u ? NORMALS[face] : vec3(0.0, 1.0, 0.0);
    vShadowPos = (uShadowMatrix * vec4(vViewPos + normal * 0.08, 1.0)).xyz;
    gl_Position = uViewProjection * vec4(vViewPos, 1.0);
}
