package ftminecraft.world;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Ensemble des chunks chargés. */
public final class World {

    private final Map<Long, Chunk> chunks = new HashMap<>();

    public void put(Chunk chunk) {
        chunks.put(chunk.key(), chunk);
    }

    public Chunk chunk(int cx, int cz) {
        return chunks.get(Chunk.key(cx, cz));
    }

    public Collection<Chunk> chunks() {
        return chunks.values();
    }

    public int size() {
        return chunks.size();
    }

    /** Identifiant du bloc en coordonnées monde */
    public int blockId(int x, int y, int z) {
        if (y < 0 || y >= Chunk.HEIGHT) {
            return 0;
        }
        Chunk chunk = chunk(x >> Chunk.SIZE_BITS, z >> Chunk.SIZE_BITS);
        return chunk == null ? 0 : chunk.get(x & (Chunk.SIZE - 1), y, z & (Chunk.SIZE - 1));
    }

    /**
     * Change un bloc en coordonnées monde.
     */
    public boolean setBlock(int x, int y, int z, Block block) {
        if (y < 0 || y >= Chunk.HEIGHT) {
            return false;
        }
        Chunk chunk = chunk(x >> Chunk.SIZE_BITS, z >> Chunk.SIZE_BITS);
        if (chunk == null) {
            return false;
        }
        chunk.set(x & (Chunk.SIZE - 1), y, z & (Chunk.SIZE - 1), block);
        chunk.markModified();
        return true;
    }
}
