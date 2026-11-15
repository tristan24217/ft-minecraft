package ftminecraft.world.gen;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

/**
 * Place les minerais en filons
 */
final class OreGenerator {
    
    private static final Block[] ORES = {Block.COAL_ORE, Block.IRON_ORE, Block.GOLD_ORE, Block.DIAMOND_ORE};
    private static final int[] VEINS = {12, 8, 2, 1};
    private static final int[] SIZE = {14, 10, 8, 6};
    private static final int[] MIN_Y = {8, 6, 5, 4};
    private static final int[] MAX_Y = {140, 72, 34, 18};

    /** Un filon ne peut pas s'étendre à plus de cette distance de son point de départ. */
    private static final double MAX_EXTENT = 6;

    private final long seed;

    OreGenerator(long seed) {
        this.seed = seed;
    }

    void generate(Chunk chunk) {
        Rng rng = new Rng();
        Rng veinRng = new Rng();
        int baseX = chunk.cx * Chunk.SIZE;
        int baseZ = chunk.cz * Chunk.SIZE;

        for (int sourceZ = chunk.cz - 1; sourceZ <= chunk.cz + 1; sourceZ++) {
            for (int sourceX = chunk.cx - 1; sourceX <= chunk.cx + 1; sourceX++) {
                rng.seed(seed, sourceX, sourceZ);
                for (int ore = 0; ore < ORES.length; ore++) {
                    for (int v = 0; v < VEINS[ore]; v++) {
                        // Tirages des filons.
                        double x = sourceX * Chunk.SIZE + rng.range(0, Chunk.SIZE);
                        double z = sourceZ * Chunk.SIZE + rng.range(0, Chunk.SIZE);
                        double y = rng.range(MIN_Y[ore], MAX_Y[ore]);
                        long veinSeed = rng.nextLong();

                        if (x < baseX - MAX_EXTENT || x > baseX + Chunk.SIZE + MAX_EXTENT
                                || z < baseZ - MAX_EXTENT || z > baseZ + Chunk.SIZE + MAX_EXTENT) {
                            continue;
                        }
                        veinRng.seed(veinSeed);
                        placeVein(chunk, veinRng, ORES[ore], SIZE[ore], x, y, z);
                    }
                }
            }
        }
    }

    private static void placeVein(Chunk chunk, Rng rng, Block ore, int size, double x, double y, double z) {
        int baseX = chunk.cx * Chunk.SIZE;
        int baseZ = chunk.cz * Chunk.SIZE;

        // Segment de direction aléatoire.
        double angle = rng.range(0, Math.PI);
        double half = size / 8.0;
        double x0 = x - Math.sin(angle) * half, x1 = x + Math.sin(angle) * half;
        double z0 = z - Math.cos(angle) * half, z1 = z + Math.cos(angle) * half;
        double y0 = y + rng.range(-1.5, 1.5), y1 = y + rng.range(-1.5, 1.5);

        for (int i = 0; i <= size; i++) {
            double t = i / (double) size;
            double centerX = Noise.lerp(x0, x1, t);
            double centerY = Noise.lerp(y0, y1, t);
            double centerZ = Noise.lerp(z0, z1, t);
            double radius = 0.5 + (0.3 + 0.9 * Math.sin(Math.PI * t)) * rng.nextDouble() * size / 12.0;

            int minX = Math.max(baseX, (int) Math.floor(centerX - radius));
            int maxX = Math.min(baseX + Chunk.SIZE - 1, (int) Math.floor(centerX + radius));
            int minZ = Math.max(baseZ, (int) Math.floor(centerZ - radius));
            int maxZ = Math.min(baseZ + Chunk.SIZE - 1, (int) Math.floor(centerZ + radius));
            int minY = Math.max(1, (int) Math.floor(centerY - radius));
            int maxY = Math.min(Chunk.HEIGHT - 1, (int) Math.floor(centerY + radius));

            for (int by = minY; by <= maxY; by++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    for (int bx = minX; bx <= maxX; bx++) {
                        double dx = bx + 0.5 - centerX;
                        double dy = by + 0.5 - centerY;
                        double dz = bz + 0.5 - centerZ;
                        if (dx * dx + dy * dy + dz * dz < radius * radius
                                && chunk.get(bx - baseX, by, bz - baseZ) == Block.STONE.ordinal()) {
                            chunk.set(bx - baseX, by, bz - baseZ, ore); // un minerai ne remplace que de la pierre
                        }
                    }
                }
            }
        }
    }
}
