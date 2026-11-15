package ftminecraft.world;

/** Types de blocs. */
public enum Block {
    AIR(false, null, null, null),
    GRASS(true, BlockTexture.GRASS_TOP, BlockTexture.GRASS_SIDE, BlockTexture.DIRT),
    DIRT(true, BlockTexture.DIRT, BlockTexture.DIRT, BlockTexture.DIRT),
    STONE(true, BlockTexture.STONE, BlockTexture.STONE, BlockTexture.STONE),
    SAND(true, BlockTexture.SAND, BlockTexture.SAND, BlockTexture.SAND),
    SNOW(true, BlockTexture.SNOW, BlockTexture.SNOW, BlockTexture.SNOW),
    SNOWY_GRASS(true, BlockTexture.SNOW, BlockTexture.SNOWY_GRASS_SIDE, BlockTexture.DIRT),
    RED_SAND(true, BlockTexture.RED_SAND, BlockTexture.RED_SAND, BlockTexture.RED_SAND),
    TERRACOTTA_RED(true, BlockTexture.TERRACOTTA_RED, BlockTexture.TERRACOTTA_RED, BlockTexture.TERRACOTTA_RED),
    TERRACOTTA_ORANGE(true, BlockTexture.TERRACOTTA_ORANGE, BlockTexture.TERRACOTTA_ORANGE, BlockTexture.TERRACOTTA_ORANGE),
    TERRACOTTA_WHITE(true, BlockTexture.TERRACOTTA_WHITE, BlockTexture.TERRACOTTA_WHITE, BlockTexture.TERRACOTTA_WHITE),
    SWAMP_GRASS(true, BlockTexture.SWAMP_GRASS_TOP, BlockTexture.SWAMP_GRASS_SIDE, BlockTexture.DIRT),
    GRAVEL(true, BlockTexture.GRAVEL, BlockTexture.GRAVEL, BlockTexture.GRAVEL),
    // Transparence de l'eau à venir.
    WATER(true, BlockTexture.WATER, BlockTexture.WATER, BlockTexture.WATER),
    ICE(true, BlockTexture.ICE, BlockTexture.ICE, BlockTexture.ICE),
    COAL_ORE(true, BlockTexture.COAL_ORE, BlockTexture.COAL_ORE, BlockTexture.COAL_ORE),
    IRON_ORE(true, BlockTexture.IRON_ORE, BlockTexture.IRON_ORE, BlockTexture.IRON_ORE),
    GOLD_ORE(true, BlockTexture.GOLD_ORE, BlockTexture.GOLD_ORE, BlockTexture.GOLD_ORE),
    DIAMOND_ORE(true, BlockTexture.DIAMOND_ORE, BlockTexture.DIAMOND_ORE, BlockTexture.DIAMOND_ORE);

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

    public boolean isOre() {
        return this == COAL_ORE || this == IRON_ORE || this == GOLD_ORE || this == DIAMOND_ORE;
    }
}
