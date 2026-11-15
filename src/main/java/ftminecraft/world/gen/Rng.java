package ftminecraft.world.gen;

/**
 * Petit générateur pseudo-aléatoire (SplitMix64).
 */
final class Rng {
    
    private long state;

    void seed(long worldSeed, int a, int b) {
        state = worldSeed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL);
        nextLong();
    }

    void seed(long value) {
        state = value;
    }

    long nextLong() {
        state += 0x9E3779B97F4A7C15L;
        long z = state;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Réel uniforme dans [0, 1[. */
    double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    /** Entier uniforme dans [0, bound[. */
    int nextInt(int bound) {
        return (int) ((nextLong() >>> 33) % bound);
    }

    double range(double min, double max) {
        return min + (max - min) * nextDouble();
    }
}
