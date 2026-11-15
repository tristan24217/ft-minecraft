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
                        int rgb = pixel(texture, x, y);
                        pixels.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) 0xFF);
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
}
