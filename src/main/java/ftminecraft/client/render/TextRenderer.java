package ftminecraft.client.render;

import ftminecraft.engine.ShaderProgram;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;


/**
 * Texte et rectangles à l'écran, en pixels
 */
public final class TextRenderer {

    // Liste des caractères disponibles
    private static final String CHARACTERS = " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`"
            + "abcdefghijklmnopqrstuvwxyz{|}~àâäçéèêëîïôöùûüÿœæÀÂÇÉÈÊËÎÏÔÙÛÜŒÆ°µ×·…«»’–—";
    private static final int FONT_SIZE = 16;
    private static final int ATLAS_SIZE = 512;
    private static final int FLOATS_PER_VERTEX = 8;
    private static final int MAX_QUADS = 8192;
    
    private final ShaderProgram shader = new ShaderProgram("/shaders/text.vert", "/shaders/text.frag");
    private final int texture;
    private final int vao = glGenVertexArrays();
    private final int vbo = glGenBuffers();
    private final FloatBuffer vertices = MemoryUtil.memAllocFloat(MAX_QUADS * 6 * FLOATS_PER_VERTEX);

    private final int[] glyphX = new int[CHARACTERS.length()];
    private final int[] glyphY = new int[CHARACTERS.length()];
    private final int[] glyphWidth = new int[CHARACTERS.length()];
    private final int lineHeight;
    private final int cellHeight;
    private float whiteU, whiteV;

    private int screenWidth, screenHeight;
    private int quadCount;

    public TextRenderer() {
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, FONT_SIZE);
        BufferedImage atlas = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = atlas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(font);
        g.setColor(Color.WHITE);
        FontMetrics metrics = g.getFontMetrics();
        lineHeight = metrics.getHeight();
        cellHeight = lineHeight + 2;

        // Coin blanc de 4 x 4 pixels, en haut à gauche.
        g.fillRect(0, 0, 4, 4);
        whiteU = 2f / ATLAS_SIZE;
        whiteV = 2f / ATLAS_SIZE;

        int x = 6;
        int y = 0;
        for (int i = 0; i < CHARACTERS.length(); i++) {
            char c = CHARACTERS.charAt(i);
            int width = metrics.charWidth(c);
            if (x + width + 1 > ATLAS_SIZE) {
                x = 0;
                y += cellHeight;
            }
            g.drawString(String.valueOf(c), x, y + metrics.getAscent());
            glyphX[i] = x;
            glyphY[i] = y;
            glyphWidth[i] = width;
            x += width + 2;
        }
        g.dispose();

        // Vers le GPU : blanc partout, seule la transparence porte la forme des lettres.
        ByteBuffer pixels = MemoryUtil.memAlloc(ATLAS_SIZE * ATLAS_SIZE * 4);
        for (int py = 0; py < ATLAS_SIZE; py++) {
            for (int px = 0; px < ATLAS_SIZE; px++) {
                int alpha = atlas.getRGB(px, py) >>> 24;
                pixels.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) alpha);
            }
        }
        pixels.flip();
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

    /** Hauteur d'une ligne de texte */
    public int lineHeight() {
        return lineHeight;
    }

    /** Largeur du texte */
    public int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += glyphWidth[glyph(text.charAt(i))];
        }
        return width;
    }

    private int glyph(char c) {
        int index = CHARACTERS.indexOf(c);
        return index >= 0 ? index : CHARACTERS.indexOf('?');
    }

    public void begin(int width, int height) {
        screenWidth = width;
        screenHeight = height;
        vertices.clear();
        quadCount = 0;
    }

    public void rect(float x, float y, float width, float height, int argb) {
        quad(x, y, x + width, y + height, whiteU, whiteV, whiteU, whiteV, argb);
    }

    /** Texte avec une ombre décalée d'un pixel pour rester lisible sur tous les fonds. */
    public int text(String text, float x, float y, int argb) {
        int shadow = (argb & 0xFF000000) | ((argb & 0xFCFCFC) >> 2);
        draw(text, x + 1, y + 1, shadow);
        return draw(text, x, y, argb);
    }

    private int draw(String text, float x, float y, int argb) {
        float start = x;
        for (int i = 0; i < text.length(); i++) {
            int g = glyph(text.charAt(i));
            int w = glyphWidth[g];
            if (text.charAt(i) != ' ') {
                quad(x, y, x + w, y + cellHeight,
                        (float) glyphX[g] / ATLAS_SIZE, (float) glyphY[g] / ATLAS_SIZE,
                        (float) (glyphX[g] + w) / ATLAS_SIZE, (float) (glyphY[g] + cellHeight) / ATLAS_SIZE, argb);
            }
            x += w;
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
