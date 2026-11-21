#version 330 core

// Un seul triangle qui couvre tout l'écran
uniform mat4 uInverseViewProjection;

out vec3 vDirection;

void main() {
    vec2 corner = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2)) * 2.0 - 1.0;
    vec4 far = uInverseViewProjection * vec4(corner, 1.0, 1.0);
    vDirection = far.xyz / far.w;
    gl_Position = vec4(corner, 1.0, 1.0);
}
