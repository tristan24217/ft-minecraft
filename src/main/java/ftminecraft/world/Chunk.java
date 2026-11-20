package ftminecraft.world;

/** Colonne de 16 x 256 x 16 blocs. */
public final class Chunk {

    public static final int SIZE = 16;
    public static final int SIZE_BITS = 4;
    public static final int HEIGHT = 256;

    public final int cx;
    public final int cz;

    private final byte[] blocks = new byte[SIZE * SIZE * HEIGHT];
    private int topY = -1;

    private int revision; // augmente à chaque modification faite par un joueur

    public Chunk(int cx, int cz) {
        this.cx = cx;
        this.cz = cz;
    }

    /** Position d'un bloc dans le tableau du chunk. */
    public static int index(int x, int y, int z) {
        return (y << 8) | (z << 4) | x;
    }

    public int get(int x, int y, int z) {
        return blocks[index(x, y, z)] & 0xFF;
    }

    public void set(int x, int y, int z, Block block) {
        setByIndex(index(x, y, z), block);
    }

    public void setByIndex(int index, Block block) {
        blocks[index] = block.id();
        int y = index >> 8;
        if (block != Block.AIR && y > topY) {
            topY = y;
        }
    }

    public int topY() {
        return topY;
    }

    public static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    public long key() {
        return key(cx, cz);
    }

    public int revision() {
        return revision;
    }

    public void markModified() {
        revision++;
    }
}
