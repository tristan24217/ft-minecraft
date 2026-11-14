package ftminecraft.world.gen;

/** 
 * Les biomes du monde.
*/
public enum Biome {
    PLAINS("Plaines", 0.00, -0.02),
    FOREST("Forêt", -0.02, -0.36),
    DESERT("Désert", 0.40, -0.30),
    CANYON("Canyon", 0.42, 0.10),
    SWAMP("Marais", 0.30, 0.44),
    TUNDRA("Toundra", -0.42, -0.14),
    MOUNTAINS("Montagnes", -0.34, 0.26),
    OCEAN("Océan et îles", 0, 0);

    static final Biome[] LAND = {PLAINS, FOREST, DESERT, CANYON, SWAMP, TUNDRA, MOUNTAINS};

    public final String label;
    final double temperature;
    final double humidity;

    Biome(String label, double temperature, double humidity) {
        this.label = label;
        this.temperature = temperature;
        this.humidity = humidity;
    }
}
