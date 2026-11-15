package ftminecraft.world.gen;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

/**
 * Creuse des grottes en "vers" : un point avance pas à pas en changeant doucement de direction, et
 * l'on vide une boule autour de lui à chaque pas.
 */
final class CaveCarver {

    private static final int RANGE = 7;              // en chunks
    private static final int MAX_LENGTH = 100;       // en pas d'un bloc
    private static final int MIN_LENGTH = 56;
    private static final int ONE_SYSTEM_IN = 7;      // un chunk source sur 7 porte un réseau
    private static final double ENTRANCE_CHANCE = 0.45;
    private static final double MAX_RADIUS = 4.2;
    private static final int FLOOR_Y = 5;

    private static final int AIR = Block.AIR.ordinal();
    private static final int WATER = Block.WATER.ordinal();
    private static final int ICE = Block.ICE.ordinal();

    private final long seed;
    private final TerrainGenerator terrain;

    CaveCarver(long seed, TerrainGenerator terrain) {
        this.seed = seed;
        this.terrain = terrain;
    }

    /** État propre à la génération d'un chunk. */
    private final class Job {
        final Chunk chunk;
        final TerrainGenerator.Lake[] lakes;
        final int baseX;
        final int baseZ;
        final TerrainGenerator.Column probe = new TerrainGenerator.Column();
        final int[][] edgeHeight = new int[4][Chunk.SIZE];
        final int[][] edgeWater = new int[4][Chunk.SIZE];
        final boolean[][] edgeKnown = new boolean[4][Chunk.SIZE];

        Job(Chunk chunk, TerrainGenerator.Lake[] lakes) {
            this.chunk = chunk;
            this.lakes = lakes;
            this.baseX = chunk.cx * Chunk.SIZE;
            this.baseZ = chunk.cz * Chunk.SIZE;
        }
    }

    void carve(Chunk chunk, TerrainGenerator.Lake[] lakes) {
        Job job = new Job(chunk, lakes);
        Rng rng = new Rng();
        Rng wormRng = new Rng();
        double centerX = job.baseX + Chunk.SIZE / 2.0;
        double centerZ = job.baseZ + Chunk.SIZE / 2.0;
        double reach = MAX_LENGTH + Chunk.SIZE;

        for (int sourceZ = chunk.cz - RANGE; sourceZ <= chunk.cz + RANGE; sourceZ++) {
            for (int sourceX = chunk.cx - RANGE; sourceX <= chunk.cx + RANGE; sourceX++) {
                rng.seed(seed, sourceX, sourceZ);
                if (rng.nextInt(ONE_SYSTEM_IN) != 0) {
                    continue;
                }
                double x = sourceX * Chunk.SIZE + rng.range(0, Chunk.SIZE);
                double z = sourceZ * Chunk.SIZE + rng.range(0, Chunk.SIZE);
                double dx = x - centerX;
                double dz = z - centerZ;
                if (dx * dx + dz * dz > reach * reach) {
                    continue;
                }

                boolean entrance = rng.nextDouble() < ENTRANCE_CHANCE;
                terrain.column((int) Math.floor(x), (int) Math.floor(z), job.probe);
                int ground = job.probe.height;
                double y;
                if (entrance) {
                    if (ground < TerrainGenerator.SEA_LEVEL + 3 || job.probe.riverValley > 0.6) {
                        continue;
                    }
                    y = ground + 1;
                } else {
                    double top = Math.max(16, Math.min(58, ground - 12));
                    y = rng.range(10, top);
                }

                int worms = 1 + rng.nextInt(3); // création des embranchements
                for (int i = 0; i < worms; i++) {
                    wormRng.seed(rng.nextLong());
                    worm(job, wormRng, x, y, z, entrance);
                }
            }
        }
    }

    private void worm(Job job, Rng rng, double x, double y, double z, boolean entrance) {
        int length = MIN_LENGTH + rng.nextInt(MAX_LENGTH - MIN_LENGTH + 1);
        double baseRadius = rng.range(1.8, 3.1);
        double yaw = rng.range(0, 2 * Math.PI);
        double pitch = entrance ? -rng.range(0.35, 0.75) : rng.range(-0.25, 0.25);
        double yawDrift = 0;
        double pitchDrift = 0;
        double centerX = job.baseX + Chunk.SIZE / 2.0;
        double centerZ = job.baseZ + Chunk.SIZE / 2.0;

        for (int step = 0; step < length; step++) {
            yawDrift = yawDrift * 0.78 + (rng.nextDouble() - 0.5) * 0.22;
            pitchDrift = pitchDrift * 0.70 + (rng.nextDouble() - 0.5) * 0.10;
            yaw += yawDrift;
            double targetPitch = entrance && step < length * 0.5 ? -0.5 : 0;
            pitch += (targetPitch - pitch) * 0.08 + pitchDrift;
            if (y < FLOOR_Y + 6) {
                pitch = Math.abs(pitch);
            }
            double horizontal = Math.cos(pitch);
            x += horizontal * Math.cos(yaw);
            y += Math.sin(pitch);
            z += horizontal * Math.sin(yaw);

            // Tunnel plus large au milieu.
            double radius = baseRadius * (0.55 + 0.65 * Math.sin(Math.PI * step / length));
            if (entrance && step < 14) {
                radius = Math.max(radius, 3.0);
            }

            double dx = x - centerX;
            double dz = z - centerZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance - Chunk.SIZE > length - step) {
                return;
            }
            if (distance < Chunk.SIZE + MAX_RADIUS) {
                carveSphere(job, x, y, z, radius);
            }
        }
    }

    private void carveSphere(Job job, double x, double y, double z, double radius) {
        int minX = Math.max(job.baseX, (int) Math.floor(x - radius));
        int maxX = Math.min(job.baseX + Chunk.SIZE - 1, (int) Math.floor(x + radius));
        int minZ = Math.max(job.baseZ, (int) Math.floor(z - radius));
        int maxZ = Math.min(job.baseZ + Chunk.SIZE - 1, (int) Math.floor(z + radius));
        int minY = Math.max(FLOOR_Y, (int) Math.floor(y - radius));
        int maxY = Math.min(Chunk.HEIGHT - 2, (int) Math.floor(y + radius));

        for (int by = minY; by <= maxY; by++) {
            for (int bz = minZ; bz <= maxZ; bz++) {
                for (int bx = minX; bx <= maxX; bx++) {
                    double dx = bx + 0.5 - x;
                    double dy = (by + 0.5 - y) * 1.15; // légèrement aplati : sol et plafond plus plats
                    double dz = bz + 0.5 - z;
                    if (dx * dx + dy * dy + dz * dz < radius * radius) {
                        carveBlock(job, bx - job.baseX, by, bz - job.baseZ);
                    }
                }
            }
        }
    }

    /** Vide un bloc, sauf si cela mettrait de l'air au contact de l'eau. */
    private void carveBlock(Job job, int x, int y, int z) {
        Chunk chunk = job.chunk;
        int id = chunk.get(x, y, z);
        if (id == AIR || isWater(id) || isWater(chunk.get(x, y + 1, z))) {
            return;
        }
        if (waterAt(job, x + 1, y, z) || waterAt(job, x - 1, y, z)
                || waterAt(job, x, y, z + 1) || waterAt(job, x, y, z - 1)) {
            return;
        }
        chunk.set(x, y, z, Block.AIR);
    }

    private static boolean isWater(int id) {
        return id == WATER || id == ICE;
    }

    /** Y a-t-il de l'eau en (x, y, z) ? */
    private boolean waterAt(Job job, int x, int y, int z) {
        int side;
        int index;
        if (x < 0) {
            side = 0;
            index = z;
        } else if (x >= Chunk.SIZE) {
            side = 1;
            index = z;
        } else if (z < 0) {
            side = 2;
            index = x;
        } else if (z >= Chunk.SIZE) {
            side = 3;
            index = x;
        } else {
            return isWater(job.chunk.get(x, y, z));
        }
        if (!job.edgeKnown[side][index]) {
            terrain.column(job.baseX + x, job.baseZ + z, job.lakes, job.probe);
            job.edgeHeight[side][index] = job.probe.height;
            job.edgeWater[side][index] = job.probe.waterLevel;
            job.edgeKnown[side][index] = true;
        }
        return y > job.edgeHeight[side][index] && y <= job.edgeWater[side][index];
    }
}
