package ftminecraft.world.gen;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

public final class TerrainGenerator {
    
    private static final int SAND_LEVEL = 60;
    private static final int ROCK_LEVEL = 80;

    public int height(int x, int z) {
        double h = 68
                + 9.0 * Math.sin(x * 0.045) * Math.cos(z * 0.038)
                + 6.0 * Math.sin((x + z) * 0.021)
                + 3.0 * Math.cos(x * 0.13 - z * 0.11);
        return (int) Math.floor(h);
    }

    public Chunk generate(int cx, int cz) {
        Chunk chunk = new Chunk(cx, cz);
        for (int z = 0; z < Chunk.SIZE; z++) {
            for (int x = 0; x < Chunk.SIZE; x++) {
                int h = height(cx * Chunk.SIZE + x, cz * Chunk.SIZE + z);
                for (int y = 0; y <= h; y++) {
                    chunk.set(x, y, z, blockAt(y, h));
                }
            }
        }
        return chunk;
    }

    private static Block blockAt(int y, int surface) {
        if (y < surface - 3 || surface >= ROCK_LEVEL) {
            return Block.STONE;
        }
        if (surface <= SAND_LEVEL) {
            return Block.SAND;
        }
        return y == surface ? Block.GRASS : Block.DIRT;
    }
}
