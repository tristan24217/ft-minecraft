package ftminecraft.client;

import org.joml.Vector3f;

/**
 * Heure de la journée, position du soleil et couleurs.
*/
public final class DayCycle {
    
    public static final double DAY_LENGTH = 20 * 60;

    // Couleur du ciel de jour ou de nuit
    private static final Vector3f DAY_ZENITH = new Vector3f(0.30f, 0.52f, 0.90f);
    private static final Vector3f DAY_HORIZON = new Vector3f(0.66f, 0.80f, 0.96f);
    private static final Vector3f SUNSET_HORIZON = new Vector3f(0.94f, 0.55f, 0.32f);
    private static final Vector3f NIGHT_ZENITH = new Vector3f(0.008f, 0.012f, 0.04f);
    private static final Vector3f NIGHT_HORIZON = new Vector3f(0.035f, 0.05f, 0.10f);

    // Lumière directe et ambiante
    private static final Vector3f SUN_LIGHT = new Vector3f(0.58f, 0.55f, 0.50f);
    private static final Vector3f SUNSET_LIGHT = new Vector3f(0.60f, 0.38f, 0.22f);
    private static final Vector3f MOON_LIGHT = new Vector3f(0.10f, 0.12f, 0.20f);
    private static final Vector3f DAY_AMBIENT = new Vector3f(0.46f, 0.48f, 0.54f);
    private static final Vector3f NIGHT_AMBIENT = new Vector3f(0.09f, 0.10f, 0.16f);

    private double time;

    private final Vector3f sunDirection = new Vector3f();
    private final Vector3f lightDirection = new Vector3f();
    private final Vector3f lightColor = new Vector3f();
    private final Vector3f ambient = new Vector3f();
    private final Vector3f zenith = new Vector3f();
    private final Vector3f horizon = new Vector3f();
    private float daylight;
    private float sunset;

    public DayCycle(double startTime) {
        setTime(startTime);
    }

    /** Fait avancer le temps du jeu, en prenant en compte le facteur speed */
    public void advance(double dt, double speed) {
        setTime(time + dt * speed / DAY_LENGTH);
    }

    public void setTime(double newTime) {
        time = newTime - Math.floor(newTime);
        update();
    }

    public double time() { return time; }

    /** Renvoie l'heure lisible */
    public String clock() {
        int minutes = (int) (time * 24 * 60);
        return String.format("%dh%02d", minutes / 60, minutes % 60);
    }

    private void update() {
        double angle = (time - 0.25) * 2 * Math.PI;
        sunDirection.set((float) Math.cos(angle), (float) Math.sin(angle), 0.35f).normalize();
        float height = sunDirection.y;

        daylight = smoothstep(-0.18f, 0.12f, height); // 0 la nuit, 1 en plein jour
        sunset = 1 - Math.min(1, Math.abs(height) / 0.28f);
        sunset *= sunset;

        if (height > -0.05f) {
            lightDirection.set(sunDirection);
            SUN_LIGHT.lerp(SUNSET_LIGHT, sunset, lightColor).mul(smoothstep(-0.05f, 0.12f, height));
        } else {
            lightDirection.set(sunDirection).negate();
            MOON_LIGHT.mul(smoothstep(0.05f, 0.25f, -height), lightColor);
        }
        NIGHT_AMBIENT.lerp(DAY_AMBIENT, daylight, ambient);

        NIGHT_ZENITH.lerp(DAY_ZENITH, daylight, zenith);
        NIGHT_HORIZON.lerp(DAY_HORIZON, daylight, horizon);
        horizon.lerp(SUNSET_HORIZON, sunset * 0.65f);
    }

    public Vector3f sunDirection() { return sunDirection; }
    public Vector3f lightDirection() { return lightDirection; }
    public Vector3f lightColor() { return lightColor; }
    public Vector3f ambient() { return ambient; }
    public Vector3f zenithColor() { return zenith; }
    public Vector3f horizonColor() { return horizon; }
    public float daylight() { return daylight; }
    public float sunset() { return sunset; }

    /** Lumière du jour pour savoir quand faire spawn les monstres */
    public static float dayLightAt(double time) {
        double angle = (time - 0.25) * 2 * Math.PI;
        double height = Math.sin(angle) / Math.sqrt(1 + 0.35 * 0.35);
        return smoothstep(-0.18f, 0.12f, (float) height);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }
}
