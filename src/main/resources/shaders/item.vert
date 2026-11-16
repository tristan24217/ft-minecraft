#version 330 core

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aUvLayer;
layout(location = 2) in float aLight;

uniform mat4 uTransform;

out vec3 vUvLayer;
out float vLight;

void main() {
    vUvLayer = aUvLayer;
    vLight = aLight;
    gl_Position = uTransform * vec4(aPosition, 1.0);
}
