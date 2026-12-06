package ftminecraft.client.audio;

import ftminecraft.world.Block;

/**
 * Les familles de bruits des blocs.
 */
public enum SoundMaterial {
    STONE(  "default_hard_footstep",   0.2f,   "default_hard_footstep",  1.0f,   "default_place_node_hard", 1.0f),
    DIRT(   "default_dirt_footstep",   0.25f,  "default_dirt_footstep",  1.0f,   "default_place_node",      1.0f),
    GRASS(  "default_grass_footstep",  0.25f,  "default_dirt_footstep",  1.0f,   "default_place_node",      1.0f),
    SAND(   "default_sand_footstep",   0.05f,  "default_sand_footstep",  0.15f,  "default_place_node",      1.0f),
    GRAVEL( "default_gravel_footstep", 0.25f,  "default_gravel_dug",     1.0f,   "default_place_node",      1.0f),
    WOOD(   "default_wood_footstep",   0.15f,  "default_wood_footstep",  1.0f,   "default_place_node_hard", 1.0f),
    LEAVES( "default_grass_footstep",  0.45f,  "default_grass_footstep", 0.7f,   "default_place_node",      1.0f),
    SNOW(   "default_snow_footstep",   0.2f,   "default_snow_footstep",  0.3f,   "default_place_node",      1.0f),
    ICE(    "default_ice_footstep",    0.15f,  "default_ice_dug",        0.5f,   "default_place_node_hard", 1.0f),
    WATER(  "default_water_footstep",  0.2f,   null,                     0f,     null,                      0f);

    public final String step;
    public final float stepGain;
    public final String dug;
    public final float dugGain;
    public final String place;
    public final float placeGain;

    SoundMaterial(String step, float stepGain, String dug, float dugGain, String place, float placeGain) {
        this.step = step;
        this.stepGain = stepGain;
        this.dug = dug;
        this.dugGain = dugGain;
        this.place = place;
        this.placeGain = placeGain;
    }

    /** Retourne la famille d'un bloc. */
    public static SoundMaterial of(Block block) {
        return switch (block) {
            case AIR -> null;
            case GRASS, SWAMP_GRASS -> GRASS;
            case DIRT -> DIRT;
            case SNOW, SNOWY_GRASS -> SNOW;
            case SAND, RED_SAND -> SAND;
            case GRAVEL -> GRAVEL;
            case WATER -> WATER;
            case ICE -> ICE;
            case OAK_LOG, PINE_LOG, PALM_LOG, CACTUS -> WOOD;
            case OAK_LEAVES, PINE_LEAVES, SWAMP_LEAVES, PALM_LEAVES -> LEAVES;
            default -> block.plant ? LEAVES : STONE;
        };
    }
}
