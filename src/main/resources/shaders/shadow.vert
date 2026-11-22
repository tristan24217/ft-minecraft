#version 330 core

layout(location = 0) in int aData;

uniform mat4 uLightViewProjection;
uniform vec3 uChunkOffset;

out vec2 vUv;
flat out float vLayer;

void main() {
    uint d = uint(aData);
    if (((d >> 19) & 7u) >= 6u) {
        // Les plantes ne projettent pas d'ombre
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }
    vec3 local = vec3(float(d & 31u), float((d >> 5) & 511u), float((d >> 14) & 31u));
    gl_Position = uLightViewProjection * vec4(local + uChunkOffset, 1.0);
}
