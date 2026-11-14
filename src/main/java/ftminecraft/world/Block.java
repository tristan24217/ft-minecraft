package ftminecraft.world;

/** Types de blocs. */
public enum Block {
    AIR(false, null, null, null),
    GRASS(true, BlockTexture.GRASS_TOP, BlockTexture.GRASS_SIDE, BlockTexture.DIRT),
    DIRT(true, BlockTexture.DIRT, BlockTexture.DIRT, BlockTexture.DIRT),
    STONE(true, BlockTexture.STONE, BlockTexture.STONE, BlockTexture.STONE),
    SAND(true, BlockTexture.SAND, BlockTexture.SAND, BlockTexture.SAND);

    private static final Block[] VALUES = values();

    public final boolean opaque;
    private final BlockTexture top;
    private final BlockTexture side;
    private final BlockTexture bottom;

    Block(boolean opaque, BlockTexture top, BlockTexture side, BlockTexture bottom) {
        this.opaque = opaque;
        this.top = top;
        this.side = side;
        this.bottom = bottom;
    }

    public byte id() {
        return (byte) ordinal();
    }

    public static Block byId(int id) {
        return VALUES[id & 0xFF];
    }

    public static int count() {
        return VALUES.length;
    }

    /** Texture d'une face. Faces : 0 = +X, 1 = -X, 2 = +Y (dessus), 3 = -Y (dessous), 4 = +Z, 5 = -Z. */
    public BlockTexture texture(int face) {
        if (face == 2) return top;
        if (face == 3) return bottom;
        return side;
    }
}
