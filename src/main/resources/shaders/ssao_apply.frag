#version 330 core

in vec2 vUv;

uniform sampler2D uOcclusion;
uniform float uStrength; // 0 : aucun effet, 1 : occlusion complète

out vec4 fragColor;

void main() {
    // Moyenne sur 4 x 4 pixels
    ivec2 size = textureSize(uOcclusion, 0);
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    float sum = 0.0;
    for (int x = -2; x < 2; x++) {
        for (int y = -2; y < 2; y++) {
            sum += texelFetch(uOcclusion, clamp(pixel + ivec2(x, y), ivec2(0), size - 1), 0).r;
        }
    }
    float ao = mix(1.0, sum / 16.0, uStrength);
    fragColor = vec4(ao, ao, ao, 1.0);
}
