#version 330 core

in vec2 vUv;

uniform sampler2D uDepth;
uniform mat4 uProjection;
uniform mat4 uInverseProjection;
uniform vec3 uKernel[16];
uniform float uRadius;

out float fragOcclusion;

const float FADE_START = 40.0;
const float FADE_END = 64.0;

/** Position du pixel dans le repère de la caméra. */
vec3 viewPosition(vec2 uv) {
    float depth = texture(uDepth, uv).r;
    vec4 p = uInverseProjection * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    float depth = texture(uDepth, vUv).r;
    if (depth >= 1.0) {
        fragOcclusion = 1.0;
        return;
    }
    vec3 position = viewPosition(vUv);
    float distance = -position.z;
    if (distance > FADE_END) {
        fragOcclusion = 1.0;
        return;
    }

    // Orientation de la surface
    vec2 texel = 1.0 / vec2(textureSize(uDepth, 0));
    vec3 right = viewPosition(vUv + vec2(texel.x, 0.0)) - position;
    vec3 left = position - viewPosition(vUv - vec2(texel.x, 0.0));
    vec3 up = viewPosition(vUv + vec2(0.0, texel.y)) - position;
    vec3 down = position - viewPosition(vUv - vec2(0.0, texel.y));
    vec3 dx = abs(right.z) < abs(left.z) ? right : left;
    vec3 dy = abs(up.z) < abs(down.z) ? up : down;
    vec3 normal = normalize(cross(dx, dy));

    // Demi-sphère tournée d'un angle différent selon le pixel
    ivec2 pixel = ivec2(gl_FragCoord.xy) & 3;
    float angle = float(pixel.x * 4 + pixel.y) * (6.2831853 / 16.0) + 0.37;
    vec3 random = vec3(cos(angle), sin(angle), 0.0);
    vec3 tangent = random - normal * dot(random, normal);
    if (dot(tangent, tangent) < 1e-4) {
        tangent = cross(normal, vec3(0.0, 0.0, 1.0));
    }
    tangent = normalize(tangent);
    mat3 tbn = mat3(tangent, cross(normal, tangent), normal);

    float occlusion = 0.0;
    for (int i = 0; i < 16; i++) {
        vec3 samplePosition = position + tbn * uKernel[i] * uRadius;
        vec4 projected = uProjection * vec4(samplePosition, 1.0);
        vec2 sampleUv = projected.xy / projected.w * 0.5 + 0.5;
        float sceneZ = viewPosition(sampleUv).z;
        // Caché si la scène est devant ce point.
        float inFront = sceneZ - samplePosition.z;
        float nearby = 1.0 - smoothstep(uRadius, 2.0 * uRadius, inFront);
        occlusion += (inFront > 0.04 ? 1.0 : 0.0) * nearby;
    }
    float ao = 1.0 - occlusion / 16.0;
    fragOcclusion = mix(ao, 1.0, smoothstep(FADE_START, FADE_END, distance));
}
