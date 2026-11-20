#version 330 core

layout(location = 0) in int aData;

uniform mat4 uViewProjection;
uniform vec3 uChunkOffset;

out vec2 vUv;
flat out float vLayer;
flat out float vLight;
out vec3 vViewPos;

const vec2 UVS[4] = vec2[4](vec2(0.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 1.0), vec2(0.0, 1.0));

// Éclairage fixe par face pour le moment
const float FACE_LIGHT[8] = float[8](0.80, 0.80, 1.00, 0.50, 0.65, 0.65, 0.92, 0.92);

void main() {
    uint d = uint(aData);
    vec3 local = vec3(float(d & 31u), float((d >> 5) & 511u), float((d >> 14) & 31u));
    uint face = (d >> 19) & 7u;
    uint corner = (d >> 22) & 3u;

    vec2 uv = UVS[corner];
    vUv = vec2(uv.x, 1.0 - uv.y);
    vLayer = float((d >> 24) & 127u);
    local.y -= float(d >> 31) * 0.125;
    vLight = FACE_LIGHT[face];

    vViewPos = local + uChunkOffset;
    gl_Position = uViewProjection * vec4(vViewPos, 1.0);
}
