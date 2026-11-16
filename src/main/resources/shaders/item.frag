#version 330 core

in vec3 vUvLayer;
in float vLight;

uniform sampler2DArray uTextures;

out vec4 fragColor;

void main() {
    vec4 texel = texture(uTextures, vUvLayer);
    if (texel.a < 0.4) {
        discard; // pixel transparent d'une plante
    }
    fragColor = vec4(texel.rgb * vLight, 1.0);
}
