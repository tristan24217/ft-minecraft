package ftminecraft.world.gen;

/**
 * Bruit de gradient 2D (Perlin) écrit à la main.
 */
public final class Noise {

    private static final double DIAGONAL = Math.sqrt(0.5);
    private static final double[] GRADIENT_X = {1, DIAGONAL, 0, -DIAGONAL, -1, -DIAGONAL, 0, DIAGONAL};
    private static final double[] GRADIENT_Y = {0, DIAGONAL, 1, DIAGONAL, 0, -DIAGONAL, -1, -DIAGONAL};
    private static final double SCALE = 1.0 / DIAGONAL;

    private final int seed;

    public Noise(long seed) {
        this.seed = (int) (seed ^ (seed >>> 32));
    }

    static int hash(int x, int y, int seed) {
        int h = seed + x * 0x27D4EB2D + y * 0x165667B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        h *= 0xC2B2AE35;
        h ^= h >>> 16;
        return h;
    }

    private double corner(int gridX, int gridY, double dx, double dy) {
        int g = hash(gridX, gridY, seed) & 7;
        return GRADIENT_X[g] * dx + GRADIENT_Y[g] * dy;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    public double sample(double x, double y) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double dx = x - x0;
        double dy = y - y0;
        double u = fade(dx);
        double v = fade(dy);

        double bottom = lerp(corner(x0, y0, dx, dy), corner(x0 + 1, y0, dx - 1, dy), u);
        double top = lerp(corner(x0, y0 + 1, dx, dy - 1), corner(x0 + 1, y0 + 1, dx - 1, dy - 1), u);
        return lerp(bottom, top, v) * SCALE;
    }

    /**
     * Bruit fractal : somme d'octaves de plus en plus fines et de moins en moins fortes
     */
    public double fbm(double x, double y, int octaves) {
        double sum = 0;
        double amplitude = 1;
        double total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amplitude * sample(x + i * 37.7, y - i * 19.3);
            total += amplitude;
            amplitude *= 0.5;
            x *= 2;
            y *= 2;
        }
        return sum / total;
    }

    /**
     * Bruit "à crêtes" dans [0, 1] pour dessiner des lignes de crête nettes,
     * ce qui donne des chaînes de montagnes plutôt que des bosses rondes.
     */
    public double ridged(double x, double y, int octaves) {
        double sum = 0;
        double amplitude = 1;
        double total = 0;
        for (int i = 0; i < octaves; i++) {
            double ridge = 1 - Math.abs(sample(x + i * 37.7, y - i * 19.3));
            sum += amplitude * ridge * ridge;
            total += amplitude;
            amplitude *= 0.5;
            x *= 2;
            y *= 2;
        }
        return sum / total;
    }

    static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 0 sous edge0, 1 au-dessus de edge1, transition douce entre les deux. */
    static double smoothstep(double edge0, double edge1, double x) {
        double t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }
}
