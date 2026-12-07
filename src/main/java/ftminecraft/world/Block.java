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
    WATER(false, BlockTexture.WATER, BlockTexture.WATER, BlockTexture.WATER),
    ICE(true, BlockTexture.ICE, BlockTexture.ICE, BlockTexture.ICE),
    COAL_ORE(true, BlockTexture.COAL_ORE, BlockTexture.COAL_ORE, BlockTexture.COAL_ORE),
    IRON_ORE(true, BlockTexture.IRON_ORE, BlockTexture.IRON_ORE, BlockTexture.IRON_ORE),
    GOLD_ORE(true, BlockTexture.GOLD_ORE, BlockTexture.GOLD_ORE, BlockTexture.GOLD_ORE),
    DIAMOND_ORE(true, BlockTexture.DIAMOND_ORE, BlockTexture.DIAMOND_ORE, BlockTexture.DIAMOND_ORE),
    OAK_LOG(true, BlockTexture.LOG_TOP, BlockTexture.OAK_LOG_SIDE, BlockTexture.LOG_TOP),
    PINE_LOG(true, BlockTexture.LOG_TOP, BlockTexture.PINE_LOG_SIDE, BlockTexture.LOG_TOP),
    PALM_LOG(true, BlockTexture.LOG_TOP, BlockTexture.PALM_LOG_SIDE, BlockTexture.LOG_TOP),
    OAK_LEAVES(true, BlockTexture.OAK_LEAVES, BlockTexture.OAK_LEAVES, BlockTexture.OAK_LEAVES),
    PINE_LEAVES(true, BlockTexture.PINE_LEAVES, BlockTexture.PINE_LEAVES, BlockTexture.PINE_LEAVES),
    SWAMP_LEAVES(true, BlockTexture.SWAMP_LEAVES, BlockTexture.SWAMP_LEAVES, BlockTexture.SWAMP_LEAVES),
    PALM_LEAVES(true, BlockTexture.PALM_LEAVES, BlockTexture.PALM_LEAVES, BlockTexture.PALM_LEAVES),
    CACTUS(true, BlockTexture.CACTUS_TOP, BlockTexture.CACTUS_SIDE, BlockTexture.CACTUS_TOP),
    TALL_GRASS(BlockTexture.TALL_GRASS),
    FERN(BlockTexture.FERN),
    FLOWER_RED(BlockTexture.FLOWER_RED),
    FLOWER_YELLOW(BlockTexture.FLOWER_YELLOW),
    FLOWER_BLUE(BlockTexture.FLOWER_BLUE),
    FLOWER_WHITE(BlockTexture.FLOWER_WHITE),
    MUSHROOM_RED(BlockTexture.MUSHROOM_RED),
    MUSHROOM_BROWN(BlockTexture.MUSHROOM_BROWN),
    DEAD_BUSH(BlockTexture.DEAD_BUSH),
    REEDS(BlockTexture.REEDS);

    private static final Block[] VALUES = values();

    public final boolean opaque;
    public final boolean plant;
    private final BlockTexture top;
    private final BlockTexture side;
    private final BlockTexture bottom;

    Block(boolean opaque, BlockTexture top, BlockTexture side, BlockTexture bottom) {
        this.opaque = opaque;
        this.plant = false;
        this.top = top;
        this.side = side;
        this.bottom = bottom;
    }

    Block(BlockTexture sprite) {
        this.opaque = false;
        this.plant = true;
        this.top = sprite;
        this.side = sprite;
        this.bottom = sprite;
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

    public boolean isLeaves() {
        return this == OAK_LEAVES || this == PINE_LEAVES || this == SWAMP_LEAVES || this == PALM_LEAVES;
    }

    /** Un bloc solide arrête le joueur. L'eau et les plantes se traversent. */
    public boolean isSolid() {
        return this != AIR && this != WATER && !plant;
    }

    /** Changement du nom de la constante vers un nom mieux lisible. */
    public String displayName() {
        return switch (this) {
            case AIR -> "Air";
            case GRASS -> "Bloc d'herbe";
            case DIRT -> "Terre";
            case STONE -> "Pierre";
            case SAND -> "Sable";
            case SNOW -> "Neige";
            case SNOWY_GRASS -> "Herbe enneigée";
            case RED_SAND -> "Sable rouge";
            case TERRACOTTA_RED -> "Terre cuite rouge";
            case TERRACOTTA_ORANGE -> "Terre cuite orange";
            case TERRACOTTA_WHITE -> "Terre cuite blanche";
            case SWAMP_GRASS -> "Herbe de marais";
            case GRAVEL -> "Gravier";
            case WATER -> "Eau";
            case ICE -> "Glace";
            case COAL_ORE -> "Minerai de charbon";
            case IRON_ORE -> "Minerai de fer";
            case GOLD_ORE -> "Minerai d'or";
            case DIAMOND_ORE -> "Minerai de diamant";
            case OAK_LOG -> "Bûche de chêne";
            case PINE_LOG -> "Bûche de sapin";
            case PALM_LOG -> "Bûche de palmier";
            case OAK_LEAVES -> "Feuilles de chêne";
            case PINE_LEAVES -> "Feuilles de sapin";
            case SWAMP_LEAVES -> "Feuilles de marais";
            case PALM_LEAVES -> "Feuilles de palmier";
            case CACTUS -> "Cactus";
            case TALL_GRASS -> "Herbes hautes";
            case FERN -> "Fougère";
            case FLOWER_RED -> "Fleur rouge";
            case FLOWER_YELLOW -> "Fleur jaune";
            case FLOWER_BLUE -> "Fleur bleue";
            case FLOWER_WHITE -> "Fleur blanche";
            case MUSHROOM_RED -> "Champignon rouge";
            case MUSHROOM_BROWN -> "Champignon brun";
            case DEAD_BUSH -> "Buisson mort";
            case REEDS -> "Roseaux";
        };
    }
}
