#version 330 core

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;

uniform mat4 uViewProjection;
uniform mat4 uModel;

out vec3 vNormal;
out vec3 vViewPos;

void main() {
    vec4 world = uModel * vec4(aPosition, 1.0);
    vNormal = normalize(transpose(inverse(mat3(uModel))) * aNormal);
    vViewPos = world.xyz;
    gl_Position = uViewProjection * world;
}
