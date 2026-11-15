package ftminecraft.client.render;

import ftminecraft.world.BlockTexture;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.*;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL30.*;

public final class BlockTextureArray {

    private static final int SIZE = 16;

    private final int id;

    public BlockTextureArray() {
        BlockTexture[] textures = BlockTexture.values();
        ByteBuffer pixels = MemoryUtil.memAlloc(SIZE * SIZE * 4 * textures.length);
        try {
            for (BlockTexture texture : textures) {
                for (int y = 0; y < SIZE; y++) {
                    for (int x = 0; x < SIZE; x++) {
                        int argb = isSprite(texture) ? sprite(texture, x, y) : 0xFF000000 | pixel(texture, x, y);
                        pixels.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
                    }
                }
            }
            pixels.flip();

            id = glGenTextures();
            glBindTexture(GL_TEXTURE_2D_ARRAY, id);
            glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA8, SIZE, SIZE, textures.length, 0,
                    GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        } finally {
            MemoryUtil.memFree(pixels);
        }

        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_LEVEL, 4);
        glGenerateMipmap(GL_TEXTURE_2D_ARRAY);
    }

    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D_ARRAY, id);
    }

    public void delete() {
        glDeleteTextures(id);
    }

    // --- Dessin des textures ---

    private static int pixel(BlockTexture texture, int x, int y) {
        switch (texture) {
            case GRASS_TOP:
                return shade(0x5E9E36, 0.82f + 0.30f * noise(x, y, 1));
            case DIRT:
                return dirt(x, y);
            case GRASS_SIDE: {
                int fringe = 2 + (int) (noise(x, 0, 7) * 3);
                return y < fringe ? shade(0x5E9E36, 0.78f + 0.30f * noise(x, y, 1)) : dirt(x, y);
            }
            case STONE: {
                float n = noise(x / 2, y, 3) * 0.6f + noise(x, y, 4) * 0.4f;
                return shade(0x7F7F7F, 0.78f + 0.34f * n);
            }
            case SAND:
                return shade(0xDCCFA0, 0.90f + 0.14f * noise(x, y, 5));
                        case SNOW:
                return shade(0xF2F6FA, 0.94f + 0.06f * noise(x, y, 6));
            case SNOWY_GRASS_SIDE: {
                // Terre surmontée d'une couche de neige de hauteur irrégulière.
                int fringe = 3 + (int) (noise(x, 0, 8) * 3);
                return y < fringe ? shade(0xF2F6FA, 0.92f + 0.08f * noise(x, y, 6)) : dirt(x, y);
            }
            case RED_SAND:
                return shade(0xC2683A, 0.90f + 0.14f * noise(x, y, 9));
            case TERRACOTTA_RED:
                return shade(0x9C4A33, 0.90f + 0.14f * noise(x / 4, y, 10));
            case TERRACOTTA_ORANGE:
                return shade(0xBE6E36, 0.90f + 0.14f * noise(x / 4, y, 11));
            case TERRACOTTA_WHITE:
                return shade(0xD9C2AA, 0.90f + 0.12f * noise(x / 4, y, 12));
            case SWAMP_GRASS_TOP:
                return shade(0x4F6B33, 0.80f + 0.30f * noise(x, y, 13));
            case SWAMP_GRASS_SIDE: {
                int fringe = 2 + (int) (noise(x, 0, 14) * 3);
                return y < fringe ? shade(0x4F6B33, 0.78f + 0.30f * noise(x, y, 13)) : dirt(x, y);
            }
            case GRAVEL: {
                float n = noise(x / 2, y / 2, 15) * 0.7f + noise(x, y, 16) * 0.3f;
                return shade(0x8A8580, 0.70f + 0.45f * n);
            }
            case WATER:
                return shade(0x2F5FB8, 0.94f + 0.10f * noise(x / 4, y / 2, 17));
            case ICE:
                return shade(0xA9CDEF, 0.94f + 0.08f * noise(x / 3, y / 3, 18));
                        case COAL_ORE:
                return ore(x, y, 0x26262A, 19);
            case IRON_ORE:
                return ore(x, y, 0xD0A27C, 20);
            case GOLD_ORE:
                return ore(x, y, 0xF4D23C, 21);
            case DIAMOND_ORE:
                return ore(x, y, 0x62E2E8, 22);
            case LOG_TOP: {
                double radius = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5));
                if (radius > 7) return shade(0x5E4630, 0.90f + 0.15f * noise(x, y, 23));
                return shade(0xB8935C, ((int) radius % 2 == 0 ? 0.86f : 1.0f) + 0.06f * noise(x, y, 23));
            }
            case OAK_LOG_SIDE:
                return shade(0x6B5234, 0.78f + 0.36f * noise(x, y / 5, 24)); // stries verticales
            case PINE_LOG_SIDE:
                return shade(0x5C3A28, 0.76f + 0.38f * noise(x, y / 6, 25));
            case PALM_LOG_SIDE:
                return shade(0x9C7C50, (y % 4 == 0 ? 0.72f : 0.95f) + 0.12f * noise(x, y, 26)); // anneaux
            case OAK_LEAVES:
                return leaves(x, y, 0x3F8C2F, 27);
            case PINE_LEAVES:
                return leaves(x, y, 0x2C5D3A, 28);
            case SWAMP_LEAVES:
                return leaves(x, y, 0x55702F, 29);
            case PALM_LEAVES:
                return leaves(x, y, 0x5AA83C, 30);
            case CACTUS_SIDE: {
                if (x % 4 == 1) return noise(x, y, 31) > 0.72f ? 0xD8E0B0 : 0x3C7430; // côtes et épines
                return shade(0x4F9240, 0.90f + 0.14f * noise(x, y, 32));
            }
            case CACTUS_TOP:
                return shade(0x4F9240, (x == 7 || x == 8 || y == 7 || y == 8 ? 0.78f : 0.95f) + 0.10f * noise(x, y, 33));
            default:
                return 0xFF00FF; // couleur d'une texture oubliée, bien visible
        }
    }

    private static int dirt(int x, int y) {
        float n = noise(x, y, 2);
        return n > 0.9f ? 0x6E6A62 : shade(0x86603F, 0.78f + 0.34f * n); // quelques cailloux gris
    }

    private static float noise(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1103515245;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65536f;
    }

    private static int shade(int rgb, float factor) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * factor));
        int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * factor));
        int b = Math.min(255, (int) ((rgb & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }

    private static int ore(int x, int y, int color, int seed) {
        if (noise(x / 2, y / 2, seed) > 0.70f) {
            return shade(color, 0.85f + 0.25f * noise(x, y, seed + 100));
        }
        return pixel(BlockTexture.STONE, x, y);
    }

    /** Feuillage : couleur de base. */
    private static int leaves(int x, int y, int color, int seed) {
        float n = noise(x, y, seed);
        if (n > 0.80f) return shade(color, 0.55f);
        return shade(color, 0.82f + 0.30f * noise(x / 2, y / 2, seed + 100));
    }

    // --- Plantes ---

    private static boolean isSprite(BlockTexture texture) {
        return texture.ordinal() >= BlockTexture.TALL_GRASS.ordinal();
    }

    private static int opaque(int rgb) {
        return 0xFF000000 | rgb;
    }

    /**
     * Pixel d'une plante, en ARGB.
     */
    private static int sprite(BlockTexture texture, int x, int y) {
        int dx = Math.abs(2 * x - 15);
        switch (texture) {
            case TALL_GRASS: {
                boolean blade = noise(x, 1, 40) > 0.38f;
                int height = 5 + (int) (noise(x, 2, 40) * 11);
                if (blade && y >= 16 - height) return opaque(shade(0x62A63A, 0.72f + 0.38f * noise(x, y, 41)));
                return 0x62A63A;
            }
            case FERN: {
                boolean stem = dx <= 1 && y >= 3;
                boolean frond = y >= 4 && y % 2 == 0 && dx <= (y - 2) * 1.1;
                if (stem || frond) return opaque(shade(0x3E7B35, 0.80f + 0.30f * noise(x, y, 42)));
                return 0x3E7B35;
            }
            case FLOWER_RED:
                return flower(x, y, 0xD8352B, 0xF2D03A);
            case FLOWER_YELLOW:
                return flower(x, y, 0xF2D03A, 0xE08A1E);
            case FLOWER_BLUE:
                return flower(x, y, 0x4A6FE0, 0xF2E9A0);
            case FLOWER_WHITE:
                return flower(x, y, 0xF4F4F0, 0xF2D03A);
            case MUSHROOM_RED:
                return mushroom(x, y, 0xC8302A, true);
            case MUSHROOM_BROWN:
                return mushroom(x, y, 0x9A6B48, false);
            case DEAD_BUSH: {
                int offset = Math.abs(x - 8);
                boolean stem = offset == 0 && y >= 9;
                boolean wide = y >= 5 && y <= 12 && offset == 12 - y;
                boolean narrow = y >= 2 && y <= 10 && (10 - y) % 2 == 0 && offset == (10 - y) / 2;
                if (stem || wide || narrow) return opaque(shade(0x7A5A36, 0.85f + 0.25f * noise(x, y, 43)));
                return 0x7A5A36;
            }
            case REEDS: {
                int top = x == 4 ? 3 : x == 8 ? 0 : x == 11 ? 5 : 99;
                boolean leaf = (x == 5 && y == 7) || (x == 9 && y == 5) || (x == 10 && y == 10) || (x == 7 && y == 11);
                if (y >= top || leaf) return opaque(shade(0x7DB24A, (y % 4 == 3 ? 0.70f : 0.95f) + 0.10f * noise(x, y, 44)));
                return 0x7DB24A;
            }
            default:
                return opaque(0xFF00FF);
        }
    }

    private static int flower(int x, int y, int petals, int heart) {
        int cx = x - 8;
        int cy = y - 4;
        if (Math.abs(cx) + Math.abs(cy) <= 1) return opaque(heart);
        if (cx * cx + cy * cy <= 6) return opaque(shade(petals, 0.88f + 0.16f * noise(x, y, 45)));
        boolean stem = x == 8 && y >= 6;
        boolean leaf = (x == 7 && y == 11) || (x == 6 && y == 10) || (x == 9 && y == 12) || (x == 10 && y == 11);
        if (stem || leaf) return opaque(0x3F8C2F);
        return 0x3F8C2F;
    }

    private static int mushroom(int x, int y, int cap, boolean dots) {
        double cx = x - 7.5;
        double cy = y - 10.5;
        if (y <= 10 && cx * cx / 22 + cy * cy / 20 <= 1) {
            if (dots && noise(x / 2, y / 2, 46) > 0.74f) return opaque(0xF2EEE6);
            return opaque(shade(cap, 0.85f + 0.22f * noise(x, y, 47)));
        }
        if ((x == 7 || x == 8) && y >= 11) return opaque(0xE6DFD0);
        return 0xE6DFD0;
    }
}
