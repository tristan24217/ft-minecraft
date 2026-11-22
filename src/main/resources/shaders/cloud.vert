#version 330 core

layout(location = 0) in vec3 aPosition; // relative au coin du maillage
layout(location = 1) in float aShade; // éclairement fixe de la face

uniform mat4 uViewProjection;
uniform vec3 uOffset;

out float vShade;
out vec3 vViewPos;

void main() {
    vShade = aShade;
    vViewPos = aPosition + uOffset;
    gl_Position = uViewProjection * vec4(vViewPos, 1.0);
}
