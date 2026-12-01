package ftminecraft.client.render;

import ftminecraft.engine.ShaderProgram;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;


/**
 * Texte et rectangles à l'écran, en pixels
 */
public final class TextRenderer {

    private static final int ATLAS_SIZE = 256;
    private static final int SPACING = 1;
    private static final int FLOATS_PER_VERTEX = 8;
    private static final int MAX_QUADS = 8192;

    /** Place d'un caractère dans l'atlas. */
    private record AtlasGlyph(int x, int y, int width) {}

    private final ShaderProgram shader = new ShaderProgram("/shaders/text.vert", "/shaders/text.frag");
    private final int texture;
    private final int vao = glGenVertexArrays();
    private final int vbo = glGenBuffers();
    private final FloatBuffer vertices = MemoryUtil.memAllocFloat(MAX_QUADS * 6 * FLOATS_PER_VERTEX);
    private final Map<Character, AtlasGlyph> atlasGlyphs = new HashMap<>();
    private final float whiteU = 1f / ATLAS_SIZE;
    private final float whiteV = 1f / ATLAS_SIZE;

    private int scale = 2;
    private int screenWidth, screenHeight;
    private int quadCount;

    public TextRenderer() {
        ByteBuffer pixels = MemoryUtil.memCalloc(ATLAS_SIZE * ATLAS_SIZE * 4);
        put(pixels, 0, 0);
        put(pixels, 1, 0);
        put(pixels, 0, 1);
        put(pixels, 1, 1);
        int x = 3;
        int y = 0;
        for (Map.Entry<Character, PixelFont.Glyph> entry : PixelFont.all()) {
            PixelFont.Glyph glyph = entry.getValue();
            if (x + glyph.width() > ATLAS_SIZE) {
                x = 0;
                y += PixelFont.HEIGHT + 1;
            }
            for (int gy = 0; gy < PixelFont.HEIGHT; gy++) {
                for (int gx = 0; gx < glyph.width(); gx++) {
                    if (glyph.pixels()[gy][gx]) {
                        put(pixels, x + gx, y + gy);
                    }
                }
            }
            atlasGlyphs.put(entry.getKey(), new AtlasGlyph(x, y, glyph.width()));
            x += glyph.width() + 1;
        }
        texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, ATLAS_SIZE, ATLAS_SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D, 0);
        MemoryUtil.memFree(pixels);

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, (long) vertices.capacity() * Float.BYTES, GL_STREAM_DRAW);
        int stride = FLOATS_PER_VERTEX * Float.BYTES;
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, stride, 0L);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, stride, 2L * Float.BYTES);
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 4, GL_FLOAT, false, stride, 4L * Float.BYTES);
        glBindVertexArray(0);
    }

    private static void put(ByteBuffer pixels, int x, int y) {
        int i = (y * ATLAS_SIZE + x) * 4;
        pixels.put(i, (byte) 255).put(i + 1, (byte) 255).put(i + 2, (byte) 255).put(i + 3, (byte) 255);
    }

    /**
     * Échelle de l'interface adaptée à la fenêtre.
     */
    public static int autoScale(int width, int height) {
        return Math.max(1, Math.min(width / 320, height / 240));
    }

    public int scale() { return scale; }

    /** Hauteur d'une ligne de texte */
    public int lineHeight() {
        return PixelFont.HEIGHT * scale;
    }

    /** Largeur du texte */
    public int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += PixelFont.get(text.charAt(i)).width() + SPACING;
        }
        return width * scale;
    }

    /**
     * Coupe un texte en lignes d'au plus maxWidth pixels, entre les mot.
     */
    public List<String> wrap(String sentence, int maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : sentence.split(" ", -1)) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (width(candidate) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            for (int i = 0; i < word.length(); i++) {
                if (!line.isEmpty() && width(line.toString() + word.charAt(i)) > maxWidth) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                line.append(word.charAt(i));
            }
        }
        lines.add(line.toString());
        return lines;
    }

    public void begin(int width, int height, int newScale) {
        screenWidth = width;
        screenHeight = height;
        scale = newScale;
        vertices.clear();
        quadCount = 0;
    }

    public void rect(float x, float y, float width, float height, int argb) {
        quad(x, y, x + width, y + height, whiteU, whiteV, whiteU, whiteV, argb);
    }

    public int text(String text, float x, float y, int argb, boolean shadow) {
        if (shadow) {
            int dark = (argb & 0xFF000000) | ((argb & 0xFCFCFC) >> 2);
            draw(text, x + scale, y + scale, dark);
        }
        return draw(text, x, y, argb);
    }

    private int draw(String text, float x, float y, int argb) {
        float start = x;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            AtlasGlyph g = atlasGlyphs.get(c);
            if (g == null) {
                g = atlasGlyphs.get('?');
            }
            if (c != ' ') {
                quad(x, y, x + g.width() * scale, y + PixelFont.HEIGHT * scale,
                        (float) g.x() / ATLAS_SIZE, (float) g.y() / ATLAS_SIZE,
                        (float) (g.x() + g.width()) / ATLAS_SIZE, (float) (g.y() + PixelFont.HEIGHT) / ATLAS_SIZE, argb);
            }
            x += (g.width() + SPACING) * scale;
        }
        return (int) (x - start);
    }

    private void quad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int argb) {
        if (quadCount >= MAX_QUADS) {
            return;
        }
        float a = (argb >>> 24) / 255f, r = ((argb >> 16) & 0xFF) / 255f;
        float gr = ((argb >> 8) & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
        vertex(x0, y0, u0, v0, r, gr, b, a);
        vertex(x0, y1, u0, v1, r, gr, b, a);
        vertex(x1, y1, u1, v1, r, gr, b, a);
        vertex(x0, y0, u0, v0, r, gr, b, a);
        vertex(x1, y1, u1, v1, r, gr, b, a);
        vertex(x1, y0, u1, v0, r, gr, b, a);
        quadCount++;
    }

    private void vertex(float x, float y, float u, float v, float r, float g, float b, float a) {
        vertices.put(x).put(y).put(u).put(v).put(r).put(g).put(b).put(a);
    }

    /** Envoie et dessine tout ce qui a été demandé depuis begin, par-dessus l'image. */
    public void end() {
        if (quadCount == 0) {
            return;
        }
        vertices.flip();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferSubData(GL_ARRAY_BUFFER, 0, vertices);

        shader.bind();
        shader.setVec2("uScreen", screenWidth, screenHeight);
        shader.setInt("uAtlas", 0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glBindVertexArray(vao);
        glDrawArrays(GL_TRIANGLES, 0, quadCount * 6);
        glBindVertexArray(0);
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
    }

    public void delete() {
        glDeleteBuffers(vbo);
        glDeleteVertexArrays(vao);
        glDeleteTextures(texture);
        MemoryUtil.memFree(vertices);
        shader.delete();
    }
}
