#version 330 core

in vec3 vDirection;

uniform vec3 uZenith;
uniform vec3 uHorizon;
uniform vec3 uSunDirection;
uniform float uDaylight;
uniform float uSunset;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

void main() {
    vec3 dir = normalize(vDirection);

    // Dégradé de l'horizon
    float up = clamp(dir.y, 0.0, 1.0);
    vec3 color = mix(uHorizon, uZenith, pow(up, 0.55));

    // Halo du soleil.
    float towardSun = max(dot(dir, uSunDirection), 0.0);
    color += vec3(0.55, 0.30, 0.12) * uSunset * pow(towardSun, 6.0) * (1.0 - up);

    // Dessin des étoiles.
    vec3 cell = floor(dir * 300.0);
    float night = 1.0 - smoothstep(0.0, 0.4, uDaylight); // Appartition la nuit
    float star = step(0.9975, hash(cell)) * night * smoothstep(0.0, 0.15, dir.y);
    color += vec3(star * (0.5 + 0.5 * hash(cell + 7.0)));

    // Soleil et lune à l'opposé.
    float sun = smoothstep(0.99935, 0.99955, dot(dir, uSunDirection));
    color = mix(color, vec3(1.0, 0.96, 0.84), sun);
    color += vec3(1.0, 0.85, 0.6) * pow(towardSun, 400.0) * 0.6;
    float moon = smoothstep(0.99955, 0.99970, dot(dir, -uSunDirection));
    color = mix(color, vec3(0.86, 0.88, 0.95), moon * (1.0 - uDaylight * 0.8));

    fragColor = vec4(color, 1.0);    
}
