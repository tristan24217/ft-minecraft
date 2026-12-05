package ftminecraft.server;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;
import ftminecraft.world.WorldEdits;
import ftminecraft.world.gen.TerrainGenerator;

/**
 * Les quelques chunks dont le serveur a besoin
 */
final class ServerWorld {
    
    private static final long UNUSED_TICKS = 30L * Server.TICKS_PER_SECOND;

    private final World world = new World();
    private final TerrainGenerator generator;
    private final WorldEdits edits;
    private final Map<Long, Long> lastUsed = new HashMap<>();
    private long tick;

    ServerWorld(long seed, WorldEdits edits) {
        this.generator = new TerrainGenerator(seed);
        this.edits = edits;
    }

    World world() {
        return world;
    }

    int loadedChunks() {
        return world.size();
    }

    void setTick(long tick) {
        this.tick = tick;
    }

    /** Le chunk, généré s'il n'est pas encore là. */
    Chunk ensureChunk(int cx, int cz) {
        long key = Chunk.key(cx, cz);
        Chunk chunk = world.chunk(cx, cz);
        if (chunk == null) {
            chunk = generator.generate(cx, cz);
            edits.applyTo(chunk);
            world.put(chunk);
        }
        lastUsed.put(key, tick);
        return chunk;
    }

    /** Le chunk de ce point et ses 8 voisins */
    void ensureAround(double x, double z) {
        int cx = (int) Math.floor(x) >> Chunk.SIZE_BITS;
        int cz = (int) Math.floor(z) >> Chunk.SIZE_BITS;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                ensureChunk(cx + dx, cz + dz);
            }
        }
    }

    void ensureAt(double x, double z) {
        ensureChunk((int) Math.floor(x) >> Chunk.SIZE_BITS, (int) Math.floor(z) >> Chunk.SIZE_BITS);
    }

    /** Le bloc en (x, y, z) en chargeant son chunk si nécessaire */
    Block block(int x, int y, int z) {
        ensureChunk(x >> Chunk.SIZE_BITS, z >> Chunk.SIZE_BITS);
        return Block.byId(world.blockId(x, y, z));
    }

    /** Change un bloc si son chunk est chargé */
    void setBlock(int x, int y, int z, Block block) {
        world.setBlock(x, y, z, block);
    }

    /** Décharge les chunks dont personne ne s'est servi depuis trop longtemps. */
    void unloadUnused() {
        Iterator<Chunk> it = world.chunks().iterator();
        while (it.hasNext()) {
            long key = it.next().key();
            Long used = lastUsed.get(key);
            if (used == null || tick - used >= UNUSED_TICKS) {
                it.remove();
                lastUsed.remove(key);
            }
        }
    }
}
