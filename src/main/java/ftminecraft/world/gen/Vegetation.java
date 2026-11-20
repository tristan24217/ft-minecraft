package ftminecraft.world.gen;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

/**
 * Pose la végétation : petites plantes, puis arbres.
 */
final class Vegetation {

    private static final int CELL = 5;        // au plus un arbre par case de 5 x 5 blocs
    private static final int MAX_REACH = 9;   // débordement max d'un arbre autour de son tronc
    private static final int SEA = TerrainGenerator.SEA_LEVEL;

    private static final int AIR = Block.AIR.ordinal();
    private static final boolean[] REPLACEABLE_BY_LOG = new boolean[256];
    private static final boolean[] REPLACEABLE_BY_LEAVES = new boolean[256];

    static {
        for (int id = 0; id < Block.count(); id++) {
            Block block = Block.byId(id);
            REPLACEABLE_BY_LEAVES[id] = block == Block.AIR || block.plant;
            REPLACEABLE_BY_LOG[id] = REPLACEABLE_BY_LEAVES[id] || block.isLeaves();
        }
    }

    private final long seed;
    private final int hashSeed;
    private final TerrainGenerator terrain;
    private final Noise patches;

    Vegetation(long seed, TerrainGenerator terrain) {
        this.seed = seed;
        this.hashSeed = (int) (seed ^ (seed >>> 32));
        this.terrain = terrain;
        this.patches = new Noise(seed + 1);
    }

    /** Ce dont on a besoin pendant la décoration d'un chunk. */
    private static final class Job {
        Chunk chunk;
        int baseX;
        int baseZ;
        final Rng rng = new Rng();
    }

    void decorate(Chunk chunk, TerrainGenerator.Lake[] lakes, int[] heights, int[] waters, Biome[] biomes) {
        Job job = new Job();
        job.chunk = chunk;
        job.baseX = chunk.cx * Chunk.SIZE;
        job.baseZ = chunk.cz * Chunk.SIZE;

        plants(job, heights, waters, biomes);
        trees(job, lakes, heights, waters, biomes);
    }

    private double random(int x, int z, int channel) {
        return (Noise.hash(x, z, hashSeed + channel * 7919) >>> 8) / (double) (1 << 24);
    }

    // petites plantes
    private void plants(Job job, int[] heights, int[] waters, Biome[] biomes) {
        Chunk chunk = job.chunk;
        for (int z = 0; z < Chunk.SIZE; z++) {
            for (int x = 0; x < Chunk.SIZE; x++) {
                int index = z * Chunk.SIZE + x;
                int ground = heights[index];
                if (ground < waters[index] || ground + 3 >= Chunk.HEIGHT || chunk.get(x, ground + 1, z) != AIR) {
                    continue;
                }
                int worldX = job.baseX + x;
                int worldZ = job.baseZ + z;
                Block soil = Block.byId(chunk.get(x, ground, z));
                double roll = random(worldX, worldZ, 1);
                double pick = random(worldX, worldZ, 2);
                Block plant = choosePlant(biomes[index], soil, ground, worldX, worldZ, roll, pick);
                if (plant == null) {
                    continue;
                }
                // Cactus et roseaux poussent sur plusieurs blocs de haut.
                int height = plant == Block.CACTUS || plant == Block.REEDS ? 1 + (int) (pick * 3) : 1;
                for (int i = 1; i <= height; i++) {
                    chunk.set(x, ground + i, z, plant);
                }
            }
        }
    }

    private Block choosePlant(Biome biome, Block soil, int ground, int x, int z, double roll, double pick) {
        boolean shore = ground <= SEA + 1;
        switch (soil) {
            case GRASS:
                switch (biome) {
                    case FOREST:
                        if (roll < 0.10) return Block.FERN;
                        if (roll < 0.17) return Block.TALL_GRASS;
                        if (roll < 0.19) return pick < 0.5 ? Block.MUSHROOM_RED : Block.MUSHROOM_BROWN;
                        if (roll < 0.20) return flowerOf(x, z, pick);
                        return null;
                    case MOUNTAINS:
                        if (roll < 0.06) return Block.TALL_GRASS;
                        if (roll < 0.075) return pick < 0.5 ? Block.FLOWER_BLUE : Block.FLOWER_WHITE;
                        return null;
                    default: {
                        boolean flowerBed = patches.sample(x / 26.0, z / 26.0) > 0.32;
                        if (roll < 0.16) return Block.TALL_GRASS;
                        if (roll < (flowerBed ? 0.30 : 0.168)) return flowerOf(x, z, pick);
                        if (!flowerBed && roll < 0.171) return Block.MUSHROOM_BROWN;
                        return null;
                    }
                }
            case SWAMP_GRASS:
                if (shore && ground <= SEA && roll < 0.30) return Block.REEDS; // au bord des mares
                if (roll < 0.12) return Block.TALL_GRASS;
                if (roll < 0.15) return Block.MUSHROOM_BROWN;
                if (roll < 0.17) return Block.FERN;
                return null;
            case SAND:
                if (biome == Biome.DESERT) {
                    if (roll < 0.004) return Block.CACTUS;
                    if (roll < 0.010) return Block.DEAD_BUSH;
                    return null;
                }
                // Plage de rivière ou de lac : quelques roseaux.
                return shore && biome != Biome.OCEAN && roll < 0.05 ? Block.REEDS : null;
            case RED_SAND:
            case TERRACOTTA_RED:
            case TERRACOTTA_ORANGE:
            case TERRACOTTA_WHITE:
                return roll < 0.012 ? Block.DEAD_BUSH : null;
            case SNOWY_GRASS:
                return roll < 0.004 ? Block.DEAD_BUSH : null;
            default:
                return null;
        }
    }

    /** Une couleur de fleur domine par zone d'une trentaine de blocs, avec quelques intruses. */
    private Block flowerOf(int x, int z, double pick) {
        Block[] flowers = {Block.FLOWER_RED, Block.FLOWER_YELLOW, Block.FLOWER_BLUE, Block.FLOWER_WHITE};
        if (pick < 0.2) {
            return flowers[(int) (pick * 5 * 4) & 3];
        }
        double zone = patches.sample(x / 34.0 + 91.7, z / 34.0 - 13.1);
        return flowers[(int) Math.floor((zone + 1) * 4) & 3];
    }

    // arbres
    private void trees(Job job, TerrainGenerator.Lake[] lakes, int[] heights, int[] waters, Biome[] biomes) {
        TerrainGenerator.Column probe = new TerrainGenerator.Column();
        int cellMinX = Math.floorDiv(job.baseX - MAX_REACH, CELL);
        int cellMaxX = Math.floorDiv(job.baseX + Chunk.SIZE - 1 + MAX_REACH, CELL);
        int cellMinZ = Math.floorDiv(job.baseZ - MAX_REACH, CELL);
        int cellMaxZ = Math.floorDiv(job.baseZ + Chunk.SIZE - 1 + MAX_REACH, CELL);

        for (int cellZ = cellMinZ; cellZ <= cellMaxZ; cellZ++) {
            for (int cellX = cellMinX; cellX <= cellMaxX; cellX++) {
                double roll = random(cellX, cellZ, 3);
                if (roll >= 0.55) {
                    continue;
                }
                int x = cellX * CELL + (int) (random(cellX, cellZ, 4) * CELL);
                int z = cellZ * CELL + (int) (random(cellX, cellZ, 5) * CELL);

                int localX = x - job.baseX;
                int localZ = z - job.baseZ;
                int ground;
                int water;
                Biome biome;
                if (localX >= 0 && localX < Chunk.SIZE && localZ >= 0 && localZ < Chunk.SIZE) {
                    int index = localZ * Chunk.SIZE + localX;
                    ground = heights[index];
                    water = waters[index];
                    biome = biomes[index];
                } else {
                    terrain.column(x, z, lakes, probe);
                    ground = probe.height;
                    water = probe.waterLevel;
                    biome = probe.biome;
                }

                if (roll >= treeDensity(biome, ground, water, x, z)) {
                    continue;
                }
                job.rng.seed(seed, x, z);
                growTree(job, biome, x, ground, z);
            }
        }
    }

    /** Probabilité qu'une case de la grille porte un arbre. */
    private double treeDensity(Biome biome, int ground, int water, int x, int z) {
        if (ground < water || ground + 48 >= Chunk.HEIGHT) {
            return 0;
        }
        boolean beach = ground <= SEA + 1;
        switch (biome) {
            case FOREST: {
                double clearing = Noise.smoothstep(-0.35, 0.15, patches.sample(x / 70.0 - 40.3, z / 70.0 + 77.9));
                return beach ? 0 : 0.55 * (0.3 + 0.7 * clearing);
            }
            case PLAINS:
                return beach ? 0 : 0.035;
            case SWAMP:
                return ground >= SEA ? 0.22 : 0;
            case TUNDRA:
                return beach ? 0 : 0.04;
            case MOUNTAINS:
                return !beach && ground <= 104 ? 0.12 : 0; // seulement sur les pentes herbeuses
            case CANYON:
                return ground > SEA + 6 ? 0.018 : 0;
            case OCEAN:
                return ground >= SEA + 1 ? 0.14 : 0; // îles
            default:
                return 0; // désert
        }
    }

    private void growTree(Job job, Biome biome, int x, int ground, int z) {
        Rng rng = job.rng;
        switch (biome) {
            case FOREST:
                if (rng.nextDouble() < 0.55) {
                    conifer(job, x, ground, z, rng.nextDouble() < 0.12);
                } else {
                    broadleaf(job, x, ground, z);
                }
                break;
            case PLAINS:
                broadleaf(job, x, ground, z);
                break;
            case SWAMP:
                willow(job, x, ground, z);
                break;
            case TUNDRA:
            case MOUNTAINS:
                conifer(job, x, ground, z, false);
                break;
            case CANYON:
                acacia(job, x, ground, z);
                break;
            case OCEAN:
                palm(job, x, ground, z);
                break;
            default:
                break;
        }
    }

    /** Feuillu : tronc droit, quelques branches obliques, une boule de feuilles au bout de chacune. */
    private void broadleaf(Job job, int x, int ground, int z) {
        Rng rng = job.rng;
        int height = 4 + rng.nextInt(4);
        double density = rng.range(0.55, 1.0);
        int top = ground + height;
        trunk(job, x, ground, z, height, Block.OAK_LOG);

        int branches = height >= 5 ? rng.nextInt(4) : 0;
        for (int i = 0; i < branches; i++) {
            double angle = rng.range(0, 2 * Math.PI);
            int length = 1 + rng.nextInt(2);
            int startY = top - 1 - rng.nextInt(2);
            double radius = rng.range(1.6, 2.3);
            double halfHeight = rng.range(1.5, 1.9);
            int px = x;
            int py = startY;
            int pz = z;
            for (int step = 1; step <= length; step++) {
                int nx = (int) Math.floor(x + 0.5 + Math.cos(angle) * step);
                int nz = (int) Math.floor(z + 0.5 + Math.sin(angle) * step);
                int ny = step == length ? startY + 1 : startY;
                logPath(job, px, py, pz, nx, ny, nz, false, Block.OAK_LOG);
                blob(job, nx + 0.5, ny + 0.5, nz + 0.5, radius, halfHeight, density, Block.OAK_LEAVES);
                px = nx;
                py = ny;
                pz = nz;
            }
        }
        // La couronne principale, centrée sur le sommet du tronc qu'elle recouvre entièrement.
        blob(job, x + 0.5, top + 0.5, z + 0.5, rng.range(2.2, 3.4), rng.range(1.6, 2.4), density, Block.OAK_LEAVES);
    }

    /** Conifère : étages de feuilles de plus en plus étroits. */
    private void conifer(Job job, int x, int ground, int z, boolean giant) {
        Rng rng = job.rng;
        int height = giant ? 14 + rng.nextInt(9) : 6 + rng.nextInt(6);
        double baseRadius = giant ? rng.range(3.4, 4.8) : 1.8 + height * 0.12 + rng.range(0, 0.6);
        double density = rng.range(0.5, 1.0);
        int foliageStart = ground + (giant ? (int) (height * rng.range(0.25, 0.4)) : 2 + rng.nextInt(2));
        int top = ground + height;
        double center = giant ? 1.0 : 0.5;
        double wrapRadius = giant ? 1.7 : 1.2;
        double[] crown = giant ? new double[]{1.7, 1.2, 1.2} : new double[]{1.2, 0.8};

        int trunkHeight = height - crown.length;
        trunk(job, x, ground, z, trunkHeight, Block.PINE_LOG);
        if (giant) {
            trunk(job, x + 1, ground, z, trunkHeight, Block.PINE_LOG);
            trunk(job, x, ground, z + 1, trunkHeight, Block.PINE_LOG);
            trunk(job, x + 1, ground, z + 1, trunkHeight, Block.PINE_LOG);
        }

        int trunkTop = ground + trunkHeight;
        for (int y = foliageStart; y <= trunkTop; y++) {
            double t = (y - foliageStart) / (double) Math.max(1, trunkTop - foliageStart);
            double radius = Noise.lerp(baseRadius, wrapRadius, t);
            if (((y - foliageStart) & 1) == 1) {
                radius -= 0.8;
            }
            disc(job, x + center, y, z + center, Math.max(wrapRadius, radius), wrapRadius, density, Block.PINE_LEAVES);
        }
        for (int i = 0; i < crown.length; i++) {
            disc(job, x + center, trunkTop + 1 + i, z + center, crown[i], crown[i], 1.0, Block.PINE_LEAVES);
        }
        if (giant) {
            leaf(job, x, top + 1, z, Block.PINE_LEAVES);
        }
    }

    /** Saule : tronc court, large couronne aplatie. */
    private void willow(Job job, int x, int ground, int z) {
        Rng rng = job.rng;
        int height = 4 + rng.nextInt(3);
        double radius = rng.range(3.5, 6.0);
        double thickness = rng.range(1.5, 2.3);
        double density = rng.range(0.7, 1.0);
        int crown = ground + height + 1;

        trunk(job, x, ground, z, height, Block.OAK_LOG);
        blob(job, x + 0.5, crown + 0.5, z + 0.5, radius, thickness, density, Block.SWAMP_LEAVES);

        int reach = (int) Math.ceil(radius);
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                double distance = Math.sqrt(dx * dx + dz * dz) / radius;
                boolean hangs = rng.nextDouble() < 0.4;
                int length = 1 + rng.nextInt(4);
                if (distance > 0.55 && distance < 1.0 && hangs) {
                    for (int i = 0; i < length; i++) {
                        leaf(job, x + dx, crown - i, z + dz, Block.SWAMP_LEAVES);
                    }
                }
            }
        }
    }

    /** Acacia : tronc penché coiffé de plateaux de feuilles. */
    private void acacia(Job job, int x, int ground, int z) {
        Rng rng = job.rng;
        int height = 5 + rng.nextInt(4);
        double angle = rng.range(0, 2 * Math.PI);
        double lean = rng.range(0.3, 0.6);
        double density = rng.range(0.6, 1.0);
        int straight = 2 + rng.nextInt(2);
        boolean fork = rng.nextDouble() < 0.55;
        double forkRadius = rng.range(2.0, 3.0);
        double crownRadius = rng.range(3.0, 4.6);

        trunk(job, x, ground, z, straight, Block.OAK_LOG);
        double tx = x + 0.5;
        double tz = z + 0.5;
        int px = x;
        int pz = z;
        for (int i = straight + 1; i <= height; i++) {
            tx += Math.cos(angle) * lean;
            tz += Math.sin(angle) * lean;
            int nx = (int) Math.floor(tx);
            int nz = (int) Math.floor(tz);
            logPath(job, px, ground + i - 1, pz, nx, ground + i, nz, true, Block.OAK_LOG);
            px = nx;
            pz = nz;
            if (fork && i == straight + 2) {
                double fx = tx;
                double fz = tz;
                int fpx = px;
                int fpz = pz;
                for (int j = 1; j <= 3; j++) {
                    fx -= Math.cos(angle) * 0.9;
                    fz -= Math.sin(angle) * 0.9;
                    int fnx = (int) Math.floor(fx);
                    int fnz = (int) Math.floor(fz);
                    logPath(job, fpx, ground + i + j - 1, fpz, fnx, ground + i + j, fnz, true, Block.OAK_LOG);
                    fpx = fnx;
                    fpz = fnz;
                }
                disc(job, fx, ground + i + 4, fz, forkRadius, 0.8, density, Block.OAK_LEAVES);
            }
        }
        disc(job, tx, ground + height + 1, tz, crownRadius, 0.8, density, Block.OAK_LEAVES);
        disc(job, tx, ground + height + 2, tz, crownRadius - 1.4, 0.8, density, Block.OAK_LEAVES);
    }

    /** Palmier : tronc qui se courbe, palmes du sommet. */
    private void palm(Job job, int x, int ground, int z) {
        Rng rng = job.rng;
        int height = 6 + rng.nextInt(5);
        double angle = rng.range(0, 2 * Math.PI);
        double bend = rng.range(0.6, 1.9);
        int fronds = 3 + rng.nextInt(3);
        double turn = rng.range(0, 2 * Math.PI);

        double tx = x + 0.5;
        double tz = z + 0.5;
        trunk(job, x, ground, z, 1, Block.PALM_LOG);
        int px = x;
        int pz = z;
        for (int i = 2; i <= height; i++) {
            double t = i / (double) height;
            tx = x + 0.5 + Math.cos(angle) * bend * t * t; // courbure de plus en plus marquée vers le haut
            tz = z + 0.5 + Math.sin(angle) * bend * t * t;
            int nx = (int) Math.floor(tx);
            int nz = (int) Math.floor(tz);
            logPath(job, px, ground + i - 1, pz, nx, ground + i, nz, true, Block.PALM_LOG);
            px = nx;
            pz = nz;
        }

        int top = ground + height + 1;
        leaf(job, px, top, pz, Block.PALM_LEAVES);
        for (int i = 0; i < fronds; i++) {
            double direction = turn + i * 2 * Math.PI / fronds + rng.range(-0.2, 0.2);
            int length = 3 + rng.nextInt(3);
            int lx = px;
            int ly = top;
            int lz = pz;
            for (int step = 1; step <= length; step++) {
                int droop = (int) Math.floor(Math.max(0, step - 1.5) * 0.6);
                int nx = (int) Math.floor(tx + Math.cos(direction) * step);
                int nz = (int) Math.floor(tz + Math.sin(direction) * step);
                leafPath(job, lx, ly, lz, nx, top - droop, nz, Block.PALM_LEAVES);
                lx = nx;
                ly = top - droop;
                lz = nz;
            }
        }
    }

    /**
     * Colonne de tronc au-dessus du sol.
     */
    private static void trunk(Job job, int x, int ground, int z, int height, Block block) {
        for (int y = ground + 1; y <= ground + height; y++) {
            log(job, x, y, z, block);
        }
        int localX = x - job.baseX;
        int localZ = z - job.baseZ;
        if (localX < 0 || localX >= Chunk.SIZE || localZ < 0 || localZ >= Chunk.SIZE) {
            return;
        }
        for (int y = ground; y > ground - 16 && y > 0 && REPLACEABLE_BY_LOG[job.chunk.get(localX, y, localZ)]; y--) {
            job.chunk.set(localX, y, localZ, block);
        }
    }

    /** Ellipsoïde de feuilles. */
    private static void blob(Job job, double cx, double cy, double cz, double radius, double halfHeight,
                             double density, Block block) {
        int reach = (int) Math.ceil(radius);
        int reachY = (int) Math.ceil(halfHeight);
        int baseX = (int) Math.floor(cx);
        int baseY = (int) Math.floor(cy);
        int baseZ = (int) Math.floor(cz);
        for (int dy = -reachY; dy <= reachY; dy++) {
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dx = -reach; dx <= reach; dx++) {
                    double ex = (baseX + dx + 0.5 - cx) / radius;
                    double ey = (baseY + dy + 0.5 - cy) / halfHeight;
                    double ez = (baseZ + dz + 0.5 - cz) / radius;
                    double d = ex * ex + ey * ey + ez * ez;
                    boolean kept = job.rng.nextDouble() < density;
                    if (d < 1 && (d < 0.45 || kept)) {
                        leaf(job, baseX + dx, baseY + dy, baseZ + dz, block);
                    }
                }
            }
        }
    }

    /** Disque horizontal de feuilles, d'un bloc d'épaisseur. */
    private static void disc(Job job, double cx, int y, double cz, double radius, double solidRadius,
                             double density, Block block) {
        int reach = (int) Math.ceil(radius);
        int baseX = (int) Math.floor(cx);
        int baseZ = (int) Math.floor(cz);
        double solid = Math.max(solidRadius, radius - 1.2);
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                double ex = baseX + dx + 0.5 - cx;
                double ez = baseZ + dz + 0.5 - cz;
                double distance = Math.sqrt(ex * ex + ez * ez);
                boolean kept = job.rng.nextDouble() < density;
                if (distance < radius && (distance < solid || kept)) {
                    leaf(job, baseX + dx, y, baseZ + dz, block);
                }
            }
        }
    }

    /**
     * Relie deux blocs par des troncs en avançant d'un seul axe à la fois.
     */
    private static void logPath(Job job, int x, int y, int z, int toX, int toY, int toZ, boolean verticalFirst,
                                Block block) {
        while (x != toX || y != toY || z != toZ) {
            boolean vertical = y != toY && (verticalFirst || (x == toX && z == toZ));
            if (vertical) {
                y += Integer.signum(toY - y);
            } else if (x != toX) {
                x += Integer.signum(toX - x);
            } else {
                z += Integer.signum(toZ - z);
            }
            log(job, x, y, z, block);
        }
    }

    /**
     * Chemin de feuilles d'une case à une autre avec un axe à la fois.
     */
    private static void leafPath(Job job, int x, int y, int z, int toX, int toY, int toZ, Block block) {
        while (x != toX || y != toY || z != toZ) {
            if (x != toX) {
                x += Integer.signum(toX - x);
            } else if (z != toZ) {
                z += Integer.signum(toZ - z);
            } else {
                y += Integer.signum(toY - y);
            }
            leaf(job, x, y, z, block);
        }
    }

    private static void log(Job job, int x, int y, int z, Block block) {
        place(job, x, y, z, block, REPLACEABLE_BY_LOG);
    }

    private static void leaf(Job job, int x, int y, int z, Block block) {
        place(job, x, y, z, block, REPLACEABLE_BY_LEAVES);
    }

    /** Écrit le bloc s'il tombe dans ce chunk et si ce qui s'y trouve peut être remplacé. */
    private static void place(Job job, int x, int y, int z, Block block, boolean[] replaceable) {
        int localX = x - job.baseX;
        int localZ = z - job.baseZ;
        if (localX < 0 || localX >= Chunk.SIZE || localZ < 0 || localZ >= Chunk.SIZE || y < 1 || y >= Chunk.HEIGHT) {
            return;
        }
        if (replaceable[job.chunk.get(localX, y, localZ)]) {
            job.chunk.set(localX, y, localZ, block);
        }
    }
}
