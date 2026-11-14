package ftminecraft.world.gen;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

import static ftminecraft.world.gen.Noise.lerp;
import static ftminecraft.world.gen.Noise.smoothstep;

/**
 * Génère le terrain à partir d'une graine.
 * toujours la même colonne, quel que soit l'ordre de chargement des chunks
 */

public final class TerrainGenerator {
    
    public static final int SEA_LEVEL = 64;
    private static final int MAX_HEIGHT = 256;

    private static final double CLIMATE_SCALE = 1.0 / 950.0;
    private static final double CONTINENT_SCALE = 1.0 / 1500.0;
    /** Largeur de la zone de mélange entre deux biomes, en unités de climat. */
    private static final double BLEND = 0.3;
    /** Seuils pour démarrer et finir la pente vers l'océan. */
    private static final double COAST_START = -0.15;
    private static final double COAST_END = -0.30;

    private static final Block[] STRATA = {
        Block.TERRACOTTA_RED, Block.TERRACOTTA_RED, Block.TERRACOTTA_ORANGE, Block.TERRACOTTA_RED,
        Block.TERRACOTTA_WHITE, Block.TERRACOTTA_ORANGE, Block.TERRACOTTA_ORANGE, Block.TERRACOTTA_RED,
        Block.TERRACOTTA_RED, Block.TERRACOTTA_WHITE, Block.TERRACOTTA_RED, Block.TERRACOTTA_ORANGE,
    };

    private static final class Column {
        int height;       // y du bloc solide le plus haut
        Biome biome;
        double dominance; // 1 au coeur d'un biome et plus faible dans les zones de transition
    }

    private final long seed;
    private final Noise temperature;
    private final Noise humidity;
    private final Noise continent;
    private final Noise hills;
    private final Noise detail;
    private final Noise ridges;
    private final Noise dunes;
    private final Noise mesas;
    private final Noise islands;
    private final Noise borders;

    public TerrainGenerator(long seed) {
        this.seed = seed;
        temperature = new Noise(seed * 31 + 1);
        humidity = new Noise(seed * 31 + 2);
        continent = new Noise(seed * 31 + 3);
        hills = new Noise(seed * 31 + 4);
        detail = new Noise(seed * 31 + 5);
        ridges = new Noise(seed * 31 + 6);
        dunes = new Noise(seed * 31 + 7);
        mesas = new Noise(seed * 31 + 8);
        islands = new Noise(seed * 31 + 9);
        borders = new Noise(seed * 31 + 10);
    }

    public long seed() {
        return seed;
    }

    public int height(int x, int z) {
        Column column = new Column();
        sample(x, z, column);
        return column.height;
    }

    public Biome biomeAt(int x, int z) {
        Column column = new Column();
        sample(x, z, column);
        return column.biome;
    }

    /**
     * Cherche le cœur de biome le plus proche de (fromX, fromZ) en examinant des anneaux de plus en
     * plus grands. Renvoie {x, z}, ou null si rien n'est trouvé dans le rayon exploré.
     */
    public int[] findNearest(Biome biome, int fromX, int fromZ) {
        final int step = 96;
        final int maxRings = 320; // environ 30 000 blocs
        Column column = new Column();
        for (int ring = 2; ring <= maxRings; ring++) {
            for (int i = -ring; i <= ring; i++) {
                // Les quatre côtés de l'anneau carré.
                int[][] candidates = {{i, -ring}, {i, ring}, {-ring, i}, {ring, i}};
                for (int[] c : candidates) {
                    int x = fromX + c[0] * step;
                    int z = fromZ + c[1] * step;
                    sample(x, z, column);
                    if (column.biome == biome && column.dominance > 0.97) {
                        return new int[]{x, z};
                    }
                }
            }
        }
        return null;
    }

    public Chunk generate(int cx, int cz) {
        Chunk chunk = new Chunk(cx, cz);
        Column column = new Column();
        for (int z = 0; z < Chunk.SIZE; z++) {
            for (int x = 0; x < Chunk.SIZE; x++) {
                int worldX = cx * Chunk.SIZE + x;
                int worldZ = cz * Chunk.SIZE + z;
                sample(worldX, worldZ, column);
                fillColumn(chunk, x, z, worldX, worldZ, column);
            }
        }
        return chunk;
    }

    private void fillColumn(Chunk chunk, int x, int z, int worldX, int worldZ, Column column) {
        int h = column.height;
        Biome biome = column.biome;

        for (int y = 0; y <= h; y++) {
            chunk.set(x, y, z, blockAt(biome, y, h, worldX, worldZ));
        }
        if (h < SEA_LEVEL) {
            for (int y = h + 1; y < SEA_LEVEL; y++) {
                chunk.set(x, y, z, Block.WATER);
            }
            chunk.set(x, SEA_LEVEL, z, biome == Biome.TUNDRA ? Block.ICE : Block.WATER);
        }
    }

    /** Choix du bloc selon la hauteur d'une colonne. */
    private Block blockAt(Biome biome, int y, int surface, int worldX, int worldZ) {
        int depth = surface - y; // 0 = bloc de surface

        if (biome == Biome.CANYON && y >= 56) {
            if (depth == 0 && surface <= SEA_LEVEL + 5) {
                return Block.RED_SAND; // fond des gorges
            }
            int wave = (int) Math.floor(2.5 * detail.sample(worldX / 70.0, worldZ / 70.0));
            return STRATA[Math.floorMod(y + wave, STRATA.length)];
        }
        if (depth > 3) {
            return Block.STONE;
        }

        if (surface < SEA_LEVEL) { // sous l'eau
            if (biome == Biome.SWAMP) return Block.DIRT;
            return surface < SEA_LEVEL - 10 ? Block.GRAVEL : Block.SAND;
        }
        boolean top = depth == 0;
        switch (biome) {
            case DESERT:
                return Block.SAND;
            case SWAMP:
                return top ? Block.SWAMP_GRASS : Block.DIRT;
            case TUNDRA:
                if (surface <= SEA_LEVEL + 1) return Block.GRAVEL; // rives gelées
                return top ? Block.SNOWY_GRASS : Block.DIRT;
            case MOUNTAINS: {
                // Limite des neiges irrégulière ; herbe au pied, roche nue entre les deux.
                double snowLine = 150 + 12 * detail.sample(worldX / 45.0, worldZ / 45.0);
                if (surface > snowLine) return depth <= 1 ? Block.SNOW : Block.STONE;
                if (surface > 104) return Block.STONE;
                if (surface <= SEA_LEVEL + 1) return Block.GRAVEL;
                return top ? Block.GRASS : Block.DIRT;
            }
            case OCEAN: // île
                if (surface <= SEA_LEVEL + 2) return Block.SAND;
                return top ? Block.GRASS : Block.DIRT;
            default: // plaines, forêt
                if (surface <= SEA_LEVEL + 1) return Block.SAND; // plage
                return top ? Block.GRASS : Block.DIRT;
        }
    }

    private void sample(int blockX, int blockZ, Column out) {
        double x = blockX;
        double z = blockZ;

        double t = 1.7 * temperature.fbm(x * CLIMATE_SCALE, z * CLIMATE_SCALE, 3);
        double h = 1.7 * humidity.fbm(x * CLIMATE_SCALE, z * CLIMATE_SCALE, 3);
        double c = continent.fbm(x * CONTINENT_SCALE, z * CONTINENT_SCALE, 4);

        // Relief terrestre
        Biome[] land = Biome.LAND;
        double nearest = Double.MAX_VALUE;
        for (Biome biome : land) {
            nearest = Math.min(nearest, climateDistance(biome, t, h));
        }
        double weightSum = 0;
        double heightSum = 0;
        double bestWeight = 0;
        for (Biome biome : land) {
            double extra = climateDistance(biome, t, h) - nearest;
            if (extra >= BLEND) {
                continue;
            }
            double weight = smoothstep(BLEND, 0, extra);
            weightSum += weight;
            heightSum += weight * landHeight(biome, x, z);
            bestWeight = Math.max(bestWeight, weight);
        }
        double landHeight = heightSum / weightSum;

        // Océan
        double ocean = smoothstep(COAST_START, COAST_END, c);
        double height = ocean > 0 ? lerp(landHeight, oceanHeight(x, z), ocean) : landHeight;

        // Biome dominant
        double wobble = 0.035 * borders.sample(x / 23.0, z / 23.0);
        Biome dominant = land[0];
        double best = Double.MAX_VALUE;
        for (Biome biome : land) {
            double d = climateDistance(biome, t + wobble, h - wobble);
            if (d < best) {
                best = d;
                dominant = biome;
            }
        }
        if (ocean + 2 * wobble > 0.5) {
            dominant = Biome.OCEAN;
        }

        out.height = (int) Math.floor(Math.max(2, Math.min(MAX_HEIGHT, height)));
        out.biome = dominant;
        double landDominance = bestWeight / weightSum;
        out.dominance = dominant == Biome.OCEAN ? ocean : landDominance * (1 - ocean);
    }

    private static double climateDistance(Biome biome, double temperature, double humidity) {
        double dt = temperature - biome.temperature;
        double dh = humidity - biome.humidity;
        return Math.sqrt(dt * dt + dh * dh);
    }

    /** Relief propre à chaque biome terrestre en blocs.*/
    private double landHeight(Biome biome, double x, double z) {
        switch (biome) {
            case PLAINS: // grandes étendues presque plates
                return 68 + 6 * hills.fbm(x / 190, z / 190, 4);

            case FOREST: // collines marquées
                return 75 + 17 * hills.fbm(x / 150, z / 150, 4) + 3 * detail.fbm(x / 35, z / 35, 2);

            case DESERT: { // larges ondulations
                double dune = 1 - Math.abs(dunes.sample((x + 0.6 * z) / 40, (z - 0.3 * x) / 95));
                return 70 + 8 * hills.fbm(x / 260, z / 260, 3) + 6 * dune * dune;
            }

            case CANYON: { // plateaux en gradins entaillés par des gorges
                double m = smoothstep(-0.14, 0.12, mesas.fbm(x / 170, z / 170, 3)) * 3;
                double step = Math.floor(m);
                double terraces = (step + smoothstep(0.70, 1.0, m - step)) / 3;
                double plateau = 70 + 48 * terraces + 2 * detail.fbm(x / 30, z / 30, 2);
                double gorge = 1 - smoothstep(0.0, 0.075, Math.abs(ridges.sample(x / 230, z / 230)));
                return lerp(plateau, SEA_LEVEL - 5, gorge * 0.95);
            }

            case SWAMP: // au ras de l'eau
                return SEA_LEVEL - 0.8 + 2.3 * detail.fbm(x / 42, z / 42, 3);

            case TUNDRA:
                return 69 + 6 * hills.fbm(x / 210, z / 210, 3) + 1.5 * detail.fbm(x / 30, z / 30, 2);

            case MOUNTAINS: { // chaînes à crêtes
                double ridge = ridges.ridged(x / 340, z / 340, 5);
                return 80 + 190 * Math.pow(ridge, 2.4) + 9 * hills.fbm(x / 90, z / 90, 3);
            }

            default:
                return SEA_LEVEL + 4;
        }
    }

    /** Fond marin, avec par endroits des îles qui émergent. */
    private double oceanHeight(double x, double z) {
        double floor = 43 + 9 * hills.fbm(x / 110, z / 110, 3);
        double island = smoothstep(0.16, 0.42, islands.fbm(x / 230, z / 230, 3));
        return floor + island * (27 + 7 * detail.fbm(x / 40, z / 40, 2));
    }
}
