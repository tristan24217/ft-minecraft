package ftminecraft.entity;

import ftminecraft.world.Block;

/**
 * Les 36 objets portés par le joueur, chacun contenant un type de bloc et une quantité.
 */
public final class Inventory {

    public static final int SIZE = 36;
    public static final int HOTBAR_SIZE = 9;
    public static final int MAX_STACK = 36;

    private final Block[] blocks = new Block[SIZE];
    private final int[] counts = new int[SIZE];
    private int selected;

    public int selectedSlot() { return selected; }

    public void select(int slot) {
        selected = Math.floorMod(slot, HOTBAR_SIZE);
    }

    public Block block(int slot) { return counts[slot] > 0 ? blocks[slot] : null; }
    public int count(int slot) { return counts[slot]; }

    /** Bloc en main, ou null si l'emplacement est vide. */
    public Block held() {
        return block(selected);
    }

    /**
     * Rangement d'un bloc.
     */
    public boolean add(Block block) {
        for (int i = 0; i < SIZE; i++) {
            if (counts[i] > 0 && counts[i] < MAX_STACK && blocks[i] == block) {
                counts[i]++;
                return true;
            }
        }
        for (int i = 0; i < SIZE; i++) {
            if (counts[i] == 0) {
                blocks[i] = block;
                counts[i] = 1;
                return true;
            }
        }
        return false;
    }

     /** Retire un bloc de l'emplacement en main. */
    public boolean removeHeld() {
        if (counts[selected] == 0) {
            return false;
        }
        counts[selected]--;
        return true;
    }

    /** Résumé de la barre rapide. */
    public String hotbarSummary() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            if (i > 0) text.append(" | ");
            text.append(i == selected ? "[" : "").append(i + 1).append(i == selected ? "] " : " ");
            text.append(counts[i] > 0 ? blocks[i].displayName() + " x" + counts[i] : "-");
        }
        return text.toString();
    }

    /** Reste-t-il de la place pour ce bloc ? */
    public boolean hasRoomFor(Block block) {
        for (int i = 0; i < SIZE; i++) {
            if (counts[i] == 0 || (counts[i] < MAX_STACK && blocks[i] == block)) {
                return true;
            }
        }
        return false;
    }
}
