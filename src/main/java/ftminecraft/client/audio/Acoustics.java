package ftminecraft.client.audio;

import org.joml.Vector3dc;

import ftminecraft.world.Block;
import ftminecraft.world.World;

/**
 * Pour savoir si on est dans une grotte
 */
public class Acoustics {
    
    private static final double RANGE = 24;
    private static final double STEP = 0.5;
    private static final double INTERVAL = 0.25; // mesure 4 fois par secondes
    private static final double CLOSED_FROM = 0.7;
    private static final double CLOSED_FULLY = 0.97;
    private static final double SMALL_ROOM = 1.5;
    private static final double BIG_ROOM = 5.5;
    private static final double SMOOTHING = 2;

    private static final double[][] DIRECTIONS = new double[26][];
    static {
        int i = 0;
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || y != 0 || z != 0) {
                        double length = Math.sqrt(x * x + y * y + z * z);
                        DIRECTIONS[i++] = new double[] {x / length, y / length, z / length};
                    }
                }
            }
        }
    }

    private double target;
    private double cave;
    private double sinceMeasure;

    public void update(World world, Vector3dc ear, double dt) {
        sinceMeasure += dt;
        if (sinceMeasure >= INTERVAL) {
            sinceMeasure = 0;
            target = measure(world, ear);
        }
        cave += (target - cave) * Math.min(1, dt * SMOOTHING);
    }

    public float cave() {
        return (float) cave;
    }

    private static double measure(World world, Vector3dc ear) {
        int stopped = 0;
        double distances = 0;
        for (double[] direction : DIRECTIONS) {
            double hit = cast(world, ear, direction);
            if (hit < RANGE) {
                stopped++;
                distances += hit;
            }
        }
        double closed = smoothstep(CLOSED_FROM, CLOSED_FULLY, stopped / (double) DIRECTIONS.length);
        if (closed == 0) {
            return 0;
        }
        double size = smoothstep(SMALL_ROOM, BIG_ROOM, distances / stopped);
        return closed * (0.2 + 0.8 * size);
    }

    /** Distance jusqu'au premier bloc solide dans cette direction. */
    private static double cast(World world, Vector3dc ear, double[] direction) {
        for (double d = STEP; d < RANGE; d += STEP) {
            int x = (int) Math.floor(ear.x() + direction[0] * d);
            int y = (int) Math.floor(ear.y() + direction[1] * d);
            int z = (int) Math.floor(ear.z() + direction[2] * d);
            if (Block.byId(world.blockId(x, y, z)).isSolid()) {
                return d;
            }
        }
        return RANGE;
    }

    private static double smoothstep(double from, double to, double value) {
        double t = Math.max(0, Math.min(1, (value - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}
