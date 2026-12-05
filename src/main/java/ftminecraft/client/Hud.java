package ftminecraft.client;

import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.glClear;

import java.util.Locale;

import ftminecraft.client.render.ItemRenderer;
import ftminecraft.client.render.TextRenderer;
import ftminecraft.client.render.WorldRenderer;
import ftminecraft.entity.Inventory;
import ftminecraft.entity.Player;
import ftminecraft.world.Block;

public final class Hud {
    
    private static final int SLOT = 20;
    private static final int ICON = 10;
    private static final int PLANT_ICON = 16;
    private static final double NAME_TIME = 2.0; // Temps d'affichage du nom du bloc
    private static final double NAME_FADE = 0.5;

    private static final int BAR_COLOR = 0xB0303030;
    private static final int SLOT_COLOR = 0xB0141414;
    private static final int SELECTED_COLOR = 0xFFF0F0F0;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    /** Symboles ascii du coeur. */
    private static final String[] HEART = {
        ".KKK.KKK.",
        "KRRRKRRRK",
        "KRWRRRRRK",
        "KRRRRRRDK",
        ".KRRRRDK.",
        "..KRRDK..",
        "...KDK...",
        "....K....",
    };
    private static final int HEART_SPACING = 8;
    private static final int HEART_HALF = 4;
    private static final int OUTLINE = 0xFF000000;
    private static final int[] FULL = {0xFFE02020, 0xFFFF9C9C, 0xFFA01010};
    private static final int[] EMPTY = {0xFF2C0C0C, 0xFF2C0C0C, 0xFF2C0C0C};

    private final TextRenderer text;
    private final ItemRenderer items;
    private final WorldRenderer world;

    private int lastSlot = -1;
    private Block lastBlock;
    private double nameShownAt = Double.NEGATIVE_INFINITY;

    public Hud(TextRenderer text, ItemRenderer items, WorldRenderer world) {
        this.text = text;
        this.items = items;
        this.world = world;
    }

    /**
     * Dessine les coeurs et la barre rapide.
     */
    public void draw(Inventory inventory, int health, int width, int height, double now) {
        int s = TextRenderer.autoScale(width, height);
        int barWidth = (Inventory.HOTBAR_SIZE * SLOT + 2) * s;
        int barHeight = (SLOT + 2) * s;
        int barX = (width - barWidth) / 2;
        int barY = height - barHeight - s;

        // Affichage du nom du bloc au changement
        int slot = inventory.selectedSlot();
        Block held = inventory.held();
        if (slot != lastSlot || held != lastBlock)  {
            lastSlot = slot;
            lastBlock = held;
            nameShownAt = now;
        }

        // Fond de la barre
        text.begin(width, height, s);
        text.rect(barX, barY, barWidth, barHeight, BAR_COLOR);
        for (int i = 0; i < Inventory.HOTBAR_SIZE; i++) {
            text.rect(slotX(barX, i, s) + s, barY + 2 * s, (SLOT - 2) * s, (SLOT - 2) * s, SLOT_COLOR);
        }
        int selectedX = slotX(barX, slot, s) - s;
        frame(selectedX, barY - s, (SLOT + 2) * s + s, (SLOT + 4) * s, 2 * s, SELECTED_COLOR);
        drawHearts(health, barX, barY - 10 * s, s);
        text.end();

        // Dessin des icones des items
        glClear(GL_DEPTH_BUFFER_BIT);
        world.bindTextures(0);
        for (int i = 0; i < Inventory.HOTBAR_SIZE; i++) {
            Block block = inventory.block(i);
            if (block != null) {
                float centerX = slotX(barX, i, s) + SLOT * s / 2f;
                float centerY = barY + s + SLOT * s / 2f;
                items.renderIcon(block, centerX, centerY, (block.plant ? PLANT_ICON : ICON) * s, width, height);
            }
        }

        // Les quantités en bas à droite de chaque emplacement.
        text.begin(width, height, s);
        for (int i = 0; i < Inventory.HOTBAR_SIZE; i++) {
            int count = inventory.count(i);
            if (count > 1) {
                String label = String.valueOf(count);
                int right = slotX(barX, i, s) + (SLOT - 1) * s;
                text.text(label, right - text.width(label), barY + (SLOT - 8) * s, TEXT_COLOR, true);
            }
        }
        double age = now - nameShownAt;
        if (held != null && age < NAME_TIME) {
            float alpha = (float) Math.min(1, (NAME_TIME - age) / NAME_FADE);
            String name = held.displayName();
            name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
            int color = ((int) (alpha * 255) << 24) | (TEXT_COLOR & 0xFFFFFF);
            text.text(name, (width - text.width(name)) / 2f, barY - 22 * s, color, true);
        }
        text.end();
    }

    /** Dessin des dix coeurs (pleins, à moitié ou vides). */
    private void drawHearts(int health, int left, int top, int s) {
        int hearts = Player.MAX_HEALTH / 2;
        for (int i = 0; i < hearts; i++) {
            int fill = Math.max(0, Math.min(2, health - 2 * i)); // 2 plein, 1 moitié, 0 vide
            heart(left + i * HEART_SPACING * s, top, s, fill >= 1 ? FULL : EMPTY, fill == 2 ? FULL : EMPTY);
        }
    }

    /** Dessine un coeur à l'aide du morif. */
    private void heart(int x, int y, int s, int[] leftColors, int[] rightColors) {
        for (int row = 0; row < HEART.length; row++) {
            String line = HEART[row];
            int start = 0;
            int startColor = 0;
            for (int col = 0; col <= line.length(); col++) {
                int color = col < line.length() ? pixelColor(line.charAt(col), col <= HEART_HALF ? leftColors : rightColors) : 0;
                if (col > 0 && color != startColor) {
                    if (startColor != 0) {
                        text.rect(x + start * s, y + row * s, (col - start) * s, s, startColor);
                    }
                    start = col;
                }
                startColor = col == 0 || color != startColor ? color : startColor;
            }
        }
    }

    private static int pixelColor(char pixel, int[] colors) {
        return switch (pixel) {
            case 'K' -> OUTLINE;
            case 'R' -> colors[0];
            case 'W' -> colors[1];
            case 'D' -> colors[2];
            default -> 0;
        };
    }

    private static int slotX(int barX, int i, int s) {
        return barX + (1 + i * SLOT) * s;
    }

    /** Dessin du cadre rectangulaire de l'item. */
    private void frame(int x, int y, int w, int h, int thickness, int color) {
        text.rect(x, y, w, thickness, color);
        text.rect(x, y + h - thickness, w, thickness, color);
        text.rect(x, y + thickness, thickness, h - 2 * thickness, color);
        text.rect(x + w - thickness, y + thickness, thickness, h - 2 * thickness, color);
    }
}
