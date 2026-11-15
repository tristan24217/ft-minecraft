package ftminecraft.world.gen;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

import static ftminecraft.world.gen.Noise.lerp;
import static ftminecraft.world.gen.Noise.smoothstep;

import java.util.Arrays;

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

    // Distance à la ligne de rivière, en unités du bruit.
    private static final double RIVER_SCALE = 1.0 / 650.0;
    private static final double RIVER_VALLEY = 0.11;  // début de la vallée
    private static final double RIVER_CHANNEL = 0.02; // bord de l'eau

    // Lacs : au plus un par case de la grille.
    private static final int LAKE_CELL = 256;
    private static final double LAKE_CHANCE = 0.6;
    private static final double LAKE_MIN_RADIUS = 14;
    private static final double LAKE_MAX_RADIUS = 44;
    private static final double LAKE_SHORE = 12;
    private static final double LAKE_WOBBLE = 6;  // irrégularité du contour
    private static final double LAKE_REACH = LAKE_MAX_RADIUS + LAKE_SHORE + LAKE_WOBBLE;

    private static final Block[] STRATA = {
        Block.TERRACOTTA_RED, Block.TERRACOTTA_RED, Block.TERRACOTTA_ORANGE, Block.TERRACOTTA_RED,
        Block.TERRACOTTA_WHITE, Block.TERRACOTTA_ORANGE, Block.TERRACOTTA_ORANGE, Block.TERRACOTTA_RED,
        Block.TERRACOTTA_RED, Block.TERRACOTTA_WHITE, Block.TERRACOTTA_RED, Block.TERRACOTTA_ORANGE,
    };

    static final class Column {
        double exactHeight;
        int height;       // y du bloc solide le plus haut
        int waterLevel;   // y du bloc d'eau le plus haut
        Biome biome;
        double dominance; // 1 au coeur d'un biome et plus faible dans les zones de transition
        double riverValley;
    }

    static final class Lake {
        final int x;
        final int z;
        final double radius;
        final int waterLevel;

        Lake(int x, int z, double radius, int waterLevel) {
            this.x = x;
            this.z = z;
            this.radius = radius;
            this.waterLevel = waterLevel;
        }
    }

    private static final Lake[] NO_LAKES = new Lake[0];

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
    private final Noise rivers;
    private final Noise riverWarp;
    private final Noise lakeShape;
    private final int lakeSeed;
    private final OreGenerator ores;
    private final CaveCarver caves;
    private final Vegetation vegetation;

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
        rivers = new Noise(seed * 31 + 11);
        riverWarp = new Noise(seed * 31 + 12);
        lakeShape = new Noise(seed * 31 + 13);
        lakeSeed = (int) (seed * 31 + 14);
        ores = new OreGenerator(seed * 31 + 15);
        caves = new CaveCarver(seed * 31 + 16, this);
         vegetation = new Vegetation(seed * 31 + 17, this);
    }

    public long seed() {
        return seed;
    }

    public int height(int x, int z) {
        Column column = new Column();
        sample(x, z, column);
        applyLakes(x, z, column, lakesNear(x, z, x, z));
        return column.height;
    }

    public Biome biomeAt(int x, int z) {
        Column column = new Column();
        sample(x, z, column);
        return column.biome;
    }

    /**
     * Cherche le coeur de biome le plus proche de (fromX, fromZ).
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
        int baseX = cx * Chunk.SIZE;
        int baseZ = cz * Chunk.SIZE;
        // Les lacs sont cherchés une fois par chunk
        Lake[] lakes = lakesNear(baseX, baseZ, baseX + Chunk.SIZE - 1, baseZ + Chunk.SIZE - 1);
        // Ce que la végétation devra savoir de chaque colonne, pour ne pas tout recalculer.
        int[] heights = new int[Chunk.SIZE * Chunk.SIZE];
        int[] waters = new int[Chunk.SIZE * Chunk.SIZE];
        Biome[] biomes = new Biome[Chunk.SIZE * Chunk.SIZE];
        for (int z = 0; z < Chunk.SIZE; z++) {
            for (int x = 0; x < Chunk.SIZE; x++) {
                int worldX = cx * Chunk.SIZE + x;
                int worldZ = cz * Chunk.SIZE + z;
                sample(worldX, worldZ, column);
                applyLakes(worldX, worldZ, column, lakes);
                fillColumn(chunk, x, z, worldX, worldZ, column);
                int index = z * Chunk.SIZE + x;
                heights[index] = column.height;
                waters[index] = column.waterLevel;
                biomes[index] = column.biome;
            }
        }
        ores.generate(chunk);
        caves.carve(chunk, lakes);
        vegetation.decorate(chunk, lakes, heights, waters, biomes);
        return chunk;
    }

    private void fillColumn(Chunk chunk, int x, int z, int worldX, int worldZ, Column column) {
        int h = column.height;
        Biome biome = column.biome;
        int water = column.waterLevel;

        for (int y = 0; y <= h; y++) {
            chunk.set(x, y, z, blockAt(biome, y, h, water, worldX, worldZ));
        }
        if (h < water) {
            for (int y = h + 1; y < water; y++) {
                chunk.set(x, y, z, Block.WATER);
            }
            chunk.set(x, SEA_LEVEL, z, biome == Biome.TUNDRA ? Block.ICE : Block.WATER);
        }
    }

    /** Choix du bloc selon la hauteur d'une colonne. */
    private Block blockAt(Biome biome, int y, int surface, int water, int worldX, int worldZ) {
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

        if (surface < water) { // sous l'eau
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

        // Creusage des rivières.
        double valley = 0;
        if (ocean < 1) {
            double river = riverDistance(x, z);
            if (river < RIVER_VALLEY) {
                valley = smoothstep(RIVER_VALLEY, RIVER_CHANNEL, river);
                double carved = lerp(height, SEA_LEVEL + 1, valley);
                if (river < RIVER_CHANNEL) {
                    carved = lerp(SEA_LEVEL + 1, SEA_LEVEL - 4.5, smoothstep(RIVER_CHANNEL, RIVER_CHANNEL * 0.3, river));
                }
                double strength = (1 - smoothstep(96, 132, height)) * (1 - ocean);
                height = Math.min(height, lerp(height, carved, strength));
            }
        }

        out.biome = dominant;
        double landDominance = bestWeight / weightSum;
        out.dominance = dominant == Biome.OCEAN ? ocean : landDominance * (1 - ocean);
        out.riverValley = valley;
        out.waterLevel = SEA_LEVEL;
        setHeight(out, height);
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

    private static void setHeight(Column column, double height) {
        column.exactHeight = Math.max(2, Math.min(MAX_HEIGHT, height));
        column.height = (int) Math.floor(column.exactHeight);
    }

    /**
     * Distance à la rivière la plus proche, en unités du bruit.
     */
    private double riverDistance(double x, double z) {
        double warpX = 38 * riverWarp.sample(x / 130, z / 130);
        double warpZ = 38 * riverWarp.sample(z / 130 + 57.3, x / 130 - 21.9);
        return Math.abs(rivers.fbm((x + warpX) * RIVER_SCALE, (z + warpZ) * RIVER_SCALE, 2));
    }

    /** Lacs dont la zone d'influence touche le rectangle donné. */
    private Lake[] lakesNear(int minX, int minZ, int maxX, int maxZ) {
        int reach = (int) Math.ceil(LAKE_REACH);
        int cellMinX = Math.floorDiv(minX - reach, LAKE_CELL);
        int cellMaxX = Math.floorDiv(maxX + reach, LAKE_CELL);
        int cellMinZ = Math.floorDiv(minZ - reach, LAKE_CELL);
        int cellMaxZ = Math.floorDiv(maxZ + reach, LAKE_CELL);

        Lake[] found = NO_LAKES;
        for (int cellZ = cellMinZ; cellZ <= cellMaxZ; cellZ++) {
            for (int cellX = cellMinX; cellX <= cellMaxX; cellX++) {
                Lake lake = lakeInCell(cellX, cellZ);
                if (lake != null) {
                    found = Arrays.copyOf(found, found.length + 1);
                    found[found.length - 1] = lake;
                }
            }
        }
        return found;
    }

    /** Le lac éventuel d'une case de la grille. */
    private Lake lakeInCell(int cellX, int cellZ) {
        int hash = Noise.hash(cellX, cellZ, lakeSeed);
        if ((hash & 0xFFFF) / 65536.0 >= LAKE_CHANCE) {
            return null;
        }
        double jitterX = 0.25 + 0.5 * ((hash >>> 16) & 0xFF) / 255.0;
        double jitterZ = 0.25 + 0.5 * ((hash >>> 24) & 0xFF) / 255.0;
        int x = (int) Math.floor((cellX + jitterX) * LAKE_CELL);
        int z = (int) Math.floor((cellZ + jitterZ) * LAKE_CELL);
        int hash2 = Noise.hash(cellZ, cellX, lakeSeed + 1);
        double radius = lerp(LAKE_MIN_RADIUS, LAKE_MAX_RADIUS, (hash2 & 0xFFFF) / 65535.0);

        Column probe = new Column();
        sample(x, z, probe);
        if (!lakeAllowed(probe)) {
            return null;
        }
        double center = probe.exactHeight;
        double lowest = center;
        int r = (int) radius;
        int[][] rim = {{r, 0}, {-r, 0}, {0, r}, {0, -r}};
        for (int[] offset : rim) {
            sample(x + offset[0], z + offset[1], probe);
            if (!lakeAllowed(probe) || Math.abs(probe.exactHeight - center) > 5) {
                return null;
            }
            lowest = Math.min(lowest, probe.exactHeight);
        }
        return new Lake(x, z, radius, (int) Math.floor(lowest) - 1);
    }

    private static boolean lakeAllowed(Column column) {
        return column.biome != Biome.OCEAN && column.biome != Biome.SWAMP && column.biome != Biome.CANYON
                && column.riverValley == 0
                && column.exactHeight >= SEA_LEVEL + 4 && column.exactHeight <= 140;
    }

    /** Creuse la cuvette des lacs proches et aplanit leurs berges au niveau de l'eau. */
    private void applyLakes(int x, int z, Column column, Lake[] lakes) {
        for (Lake lake : lakes) {
            double dx = x - lake.x;
            double dz = z - lake.z;
            double limit = lake.radius + LAKE_SHORE;
            if (Math.abs(dx) > limit + LAKE_WOBBLE || Math.abs(dz) > limit + LAKE_WOBBLE) {
                continue;
            }
            double distance = Math.sqrt(dx * dx + dz * dz) + LAKE_WOBBLE * lakeShape.sample(x / 14.0, z / 14.0);
            if (distance >= limit) {
                continue;
            }
            double level = lake.waterLevel;
            if (distance < lake.radius) {
                // Cuvette
                double t = Math.max(0, distance) / lake.radius;
                setHeight(column, level - 1.5 - lake.radius / 8 * (1 - t * t));
                column.waterLevel = lake.waterLevel;
            } else {
                // Berge
                double shore = smoothstep(limit, lake.radius, distance);
                if (column.exactHeight < level) {
                    shore = smoothstep(0, 0.5, shore);
                }
                setHeight(column, shore >= 1 ? level : lerp(column.exactHeight, level, shore));
            }
        }
    }

    void column(int x, int z, Column out) {
        sample(x, z, out);
    }

    void column(int x, int z, Lake[] lakes, Column out) {
        sample(x, z, out);
        applyLakes(x, z, out, lakes);
    }
}
