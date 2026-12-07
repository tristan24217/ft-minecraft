package ftminecraft.client;

import ftminecraft.client.render.ItemRenderer;
import ftminecraft.client.render.TextRenderer;
import ftminecraft.client.render.WorldRenderer;
import ftminecraft.engine.Input;
import ftminecraft.entity.Inventory;
import ftminecraft.world.Block;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;

import java.util.Locale;
import java.util.function.ObjIntConsumer;

/**
 * L'écran d'inventaire comme celui de Minecraft : les 27 emplacements du sac au-dessus, la
 * barre rapide en dessous. On prend une pile avec la souris et on peut la poser ailleurs
 */
public final class InventoryScreen {

    private static final int SLOT = 20;
    private static final int PADDING = 8;
    private static final int TITLE = 12;
    private static final int GAP = 6;
    private static final int ROWS = (Inventory.SIZE - Inventory.HOTBAR_SIZE) / Inventory.HOTBAR_SIZE;
    private static final int ICON = 10;
    private static final int PLANT_ICON = 16;
    private static final int PANEL_WIDTH = Inventory.HOTBAR_SIZE * SLOT + 2 * PADDING;
    private static final int PANEL_HEIGHT = PADDING + TITLE + ROWS * SLOT + GAP + SLOT + PADDING;

    private static final int DIM_COLOR = 0x90000000;
    private static final int PANEL_COLOR = 0xE0303030;
    private static final int SLOT_COLOR = 0xFF141414;
    private static final int HOVER_COLOR = 0xFF464646;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int TITLE_COLOR = 0xFFD0D0D0;
    private static final int TOOLTIP_COLOR = 0xF0100010;

    private final TextRenderer text;
    private final ItemRenderer items;
    private final WorldRenderer world;
    private final ObjIntConsumer<Block> toss;

    private boolean open;
    private Block carried;
    private int carriedCount;

    public InventoryScreen(TextRenderer text, ItemRenderer items, WorldRenderer world, ObjIntConsumer<Block> toss) {
        this.text = text;
        this.items = items;
        this.world = world;
        this.toss = toss;
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        open = true;
    }

    /**
     * Ferme l'écran et range la pile tenue par la souris.
     */
    public void close(Inventory inventory) {
        open = false;
        if (carriedCount > 0) {
            int left = carriedCount - inventory.add(carried, carriedCount);
            if (left > 0) {
                toss.accept(carried, left);
            }
            carriedCount = 0;
        }
    }

    /** La souris tient-elle une pile ? */
    public boolean isCarrying() {
        return carriedCount > 0;
    }

    /** Ajoute la pile tenue par la souris à cet inventaire. */
    public void addCarriedTo(Inventory inventory) {
        if (carriedCount > 0) {
            inventory.add(carried, carriedCount);
        }
    }

    /** Le bloc de ce qui reste après close(), à jeter. */
    public Block carried() {
        return carried;
    }

    /** Les clics et les touches de l'image. */
    public boolean update(Input input, Inventory inventory, int width, int height) {
        double x = input.cursorX();
        double y = input.cursorY();
        int slot = slotAt(x, y, width, height);
        if (slot < 0) {
            return carriedCount > 0 && !insidePanel(x, y, width, height) && tossCarried(input);
        }
        boolean shift = input.isDown(GLFW_KEY_LEFT_SHIFT) || input.isDown(GLFW_KEY_RIGHT_SHIFT);
        boolean control = input.isDown(GLFW_KEY_LEFT_CONTROL) || input.isDown(GLFW_KEY_RIGHT_CONTROL);
        boolean changed = false;
        if (input.wasPressed(GLFW_KEY_Q) && carriedCount == 0 && inventory.count(slot) > 0) {
            Block block = inventory.block(slot);
            int count = control ? inventory.count(slot) : 1;
            inventory.set(slot, block, inventory.count(slot) - count);
            toss.accept(block, count);
            changed = true;
        }
        if (input.leftClicked()) {
            changed |= shift && carriedCount == 0 ? quickMove(inventory, slot) : leftClick(inventory, slot);
        } else if (input.rightClicked()) {
            changed |= rightClick(inventory, slot);
        }
        for (int i = 0; i < Inventory.HOTBAR_SIZE; i++) {
            if (input.wasPressed(GLFW_KEY_1 + i) && carriedCount == 0 && i != slot) {
                Block block = inventory.block(slot);
                int count = inventory.count(slot);
                inventory.set(slot, inventory.block(i), inventory.count(i));
                inventory.set(i, block, count);
                changed = true;
            }
        }
        return changed;
    }

    /** Clic hors de l'écran : toute la pile tenue tombe (clic gauche), ou un seul bloc (clic droit). */
    private boolean tossCarried(Input input) {
        int count = input.leftClicked() ? carriedCount : input.rightClicked() ? 1 : 0;
        if (count == 0) {
            return false;
        }
        toss.accept(carried, count);
        carriedCount -= count;
        return true;
    }

    /** Prendre toute la pile, la poser, compléter une pile du même bloc, ou échanger les deux. */
    private boolean leftClick(Inventory inventory, int slot) {
        Block block = inventory.block(slot);
        int count = inventory.count(slot);
        if (carriedCount == 0) {
            if (count == 0) {
                return false;
            }
            carried = block;
            carriedCount = count;
            inventory.set(slot, null, 0);
        } else if (count == 0) {
            inventory.set(slot, carried, carriedCount);
            carriedCount = 0;
        } else if (block == carried) {
            int moved = Math.min(carriedCount, Inventory.MAX_STACK - count);
            if (moved == 0) {
                return false;
            }
            inventory.set(slot, block, count + moved);
            carriedCount -= moved;
        } else {
            inventory.set(slot, carried, carriedCount);
            carried = block;
            carriedCount = count;
        }
        return true;
    }

    /** Prendre la moitié d'une pile ou poser un seul bloc. */
    private boolean rightClick(Inventory inventory, int slot) {
        Block block = inventory.block(slot);
        int count = inventory.count(slot);
        if (carriedCount == 0) {
            if (count == 0) {
                return false;
            }
            int taken = (count + 1) / 2;
            carried = block;
            carriedCount = taken;
            inventory.set(slot, block, count - taken);
            return true;
        }
        if (count == 0 || (block == carried && count < Inventory.MAX_STACK)) {
            inventory.set(slot, carried, count + 1);
            carriedCount--;
            return true;
        }
        return false;
    }

    /** Envoie la pile de l'autre côté. */
    private boolean quickMove(Inventory inventory, int slot) {
        Block block = inventory.block(slot);
        int count = inventory.count(slot);
        if (count == 0) {
            return false;
        }
        boolean fromHotbar = slot < Inventory.HOTBAR_SIZE;
        int first = fromHotbar ? Inventory.HOTBAR_SIZE : 0;
        int last = fromHotbar ? Inventory.SIZE : Inventory.HOTBAR_SIZE;
        for (int pass = 0; pass < 2 && count > 0; pass++) {
            for (int i = first; i < last && count > 0; i++) {
                int there = inventory.count(i);
                boolean fits = pass == 0 ? there > 0 && inventory.block(i) == block : there == 0;
                if (fits) {
                    int moved = Math.min(count, Inventory.MAX_STACK - there);
                    inventory.set(i, block, there + moved);
                    count -= moved;
                }
            }
        }
        if (count == inventory.count(slot)) {
            return false;
        }
        inventory.set(slot, block, count);
        return true;
    }

    /** Dessine l'écran, par-dessus le jeu assombri. */
    public void draw(Inventory inventory, Input input, int width, int height) {
        int s = TextRenderer.autoScale(width, height);
        int left = panelLeft(width, s);
        int top = panelTop(height, s);
        int hovered = slotAt(input.cursorX(), input.cursorY(), width, height);
        float mouseX = (float) input.cursorX();
        float mouseY = (float) input.cursorY();

        // Le fond, le titre et les emplacements.
        text.begin(width, height, s);
        text.rect(0, 0, width, height, DIM_COLOR);
        text.rect(left, top, PANEL_WIDTH * s, PANEL_HEIGHT * s, PANEL_COLOR);
        text.text("Inventaire", left + PADDING * s, top + (PADDING - 2) * s, TITLE_COLOR, false);
        for (int i = 0; i < Inventory.SIZE; i++) {
            text.rect(slotX(i, left, s) + s, slotY(i, top, s) + s, (SLOT - 2) * s, (SLOT - 2) * s,
                    i == hovered ? HOVER_COLOR : SLOT_COLOR);
        }
        text.end();

        // Les icônes.
        glClear(GL_DEPTH_BUFFER_BIT);
        world.bindTextures(0);
        for (int i = 0; i < Inventory.SIZE; i++) {
            Block block = inventory.block(i);
            if (block != null) {
                icon(block, slotX(i, left, s) + SLOT * s / 2f, slotY(i, top, s) + SLOT * s / 2f, s, width, height);
            }
        }
        if (carriedCount > 0) {
            glClear(GL_DEPTH_BUFFER_BIT);
            icon(carried, mouseX, mouseY, s, width, height);
        }

        // Les quantités, le nom du bloc survolé.
        text.begin(width, height, s);
        for (int i = 0; i < Inventory.SIZE; i++) {
            count(inventory.count(i), slotX(i, left, s), slotY(i, top, s), s);
        }
        if (carriedCount > 0) {
            count(carriedCount, (int) (mouseX - SLOT * s / 2f), (int) (mouseY - SLOT * s / 2f), s);
        } else if (hovered >= 0 && inventory.block(hovered) != null) {
            String name = inventory.block(hovered).displayName();
            name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
            float x = mouseX + 10 * s;
            float y = mouseY - 12 * s;
            text.rect(x - 3 * s, y - 3 * s, text.width(name) + 6 * s, text.lineHeight() + 5 * s, TOOLTIP_COLOR);
            text.text(name, x, y, TEXT_COLOR, true);
        }
        text.end();
    }

    private void icon(Block block, float centerX, float centerY, int s, int width, int height) {
        items.renderIcon(block, centerX, centerY, (block.plant ? PLANT_ICON : ICON) * s, width, height);
    }

    /** La quantité en bas à droite de l'emplacement. */
    private void count(int count, int x, int y, int s) {
        if (count > 1) {
            String label = String.valueOf(count);
            text.text(label, x + (SLOT - 1) * s - text.width(label), y + (SLOT - 9) * s, TEXT_COLOR, true);
        }
    }

    /** L'emplacement sous ce point de l'écran. */
    private int slotAt(double x, double y, int width, int height) {
        int s = TextRenderer.autoScale(width, height);
        int left = panelLeft(width, s);
        int top = panelTop(height, s);
        for (int i = 0; i < Inventory.SIZE; i++) {
            int sx = slotX(i, left, s);
            int sy = slotY(i, top, s);
            if (x >= sx && x < sx + SLOT * s && y >= sy && y < sy + SLOT * s) {
                return i;
            }
        }
        return -1;
    }

    private static boolean insidePanel(double x, double y, int width, int height) {
        int s = TextRenderer.autoScale(width, height);
        int left = panelLeft(width, s);
        int top = panelTop(height, s);
        return x >= left && x < left + PANEL_WIDTH * s && y >= top && y < top + PANEL_HEIGHT * s;
    }

    private static int panelLeft(int width, int s) {
        return (width - PANEL_WIDTH * s) / 2;
    }

    private static int panelTop(int height, int s) {
        return (height - PANEL_HEIGHT * s) / 2;
    }

    private static int slotX(int i, int left, int s) {
        return left + (PADDING + (i % Inventory.HOTBAR_SIZE) * SLOT) * s;
    }

    private static int slotY(int i, int top, int s) {
        if (i < Inventory.HOTBAR_SIZE) {
            return top + (PADDING + TITLE + ROWS * SLOT + GAP) * s;
        }
        int row = (i - Inventory.HOTBAR_SIZE) / Inventory.HOTBAR_SIZE;
        return top + (PADDING + TITLE + row * SLOT) * s;
    }
}
