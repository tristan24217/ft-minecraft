package ftminecraft.entity;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;

import ftminecraft.world.Block;

/**
 * Les 36 objets portés par le joueur, chacun contenant un type de bloc et une quantité.
 */
public final class Inventory {

    public static final int SIZE = 36;
    public static final int HOTBAR_SIZE = 9;
    public static final int MAX_STACK = 64;

    private final Block[] blocks = new Block[SIZE];
    private final int[] counts = new int[SIZE];
    private int selected;

    public int selectedSlot() { return selected; }

    public void select(int slot) {
        selected = Math.floorMod(slot, HOTBAR_SIZE);
    }

    public Block block(int slot) { return counts[slot] > 0 ? blocks[slot] : null; }
    public int count(int slot) { return counts[slot]; }

    /** Remplace le contenu d'un emplacement */
    public void set(int slot, Block block, int count) {
        boolean empty = block == null || count <= 0;
        blocks[slot] = empty ? null : block;
        counts[slot] = empty ? 0 : Math.min(count, MAX_STACK);
    }

    /** Renvoie le bloc en main. */
    public Block held() {
        return block(selected);
    }

    /** Rangement d'un bloc. */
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

    /** Nombre total de blocs portés. */
    public int totalCount() {
        int total = 0;
        for (int count : counts) {
            total += count;
        }
        return total;
    }

    /** Écrit l'inventaire */
    public void write(DataOutput out) throws IOException {
        out.writeByte(selected);
        out.writeByte(SIZE);
        for (int i = 0; i < SIZE; i++) {
            boolean empty = counts[i] == 0;
            out.writeByte(empty ? 0 : blocks[i].id());
            out.writeByte(empty ? 0 : counts[i]);
        }
    }

    /** Relit l'inventaire. */
    public void read(DataInput in) throws IOException {
        int newSelected = in.readUnsignedByte();
        int size = in.readUnsignedByte();
        if (newSelected >= HOTBAR_SIZE || size != SIZE) {
            throw new IOException("inventaire invalide");
        }
        Block[] newBlocks = new Block[SIZE];
        int[] newCounts = new int[SIZE];
        for (int i = 0; i < SIZE; i++) {
            int id = in.readUnsignedByte();
            int count = in.readUnsignedByte();
            if (id >= Block.count() || count > MAX_STACK) {
                throw new IOException("emplacement " + i + " invalide");
            }
            if (count > 0 && id != Block.AIR.ordinal()) {
                newBlocks[i] = Block.byId(id);
                newCounts[i] = count;
            }
        }
        System.arraycopy(newBlocks, 0, blocks, 0, SIZE);
        System.arraycopy(newCounts, 0, counts, 0, SIZE);
        selected = newSelected;
    }

    /** L'inventaire en octets, pour l'envoyer au serveur ou au client. */
    public byte[] toBytes() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            write(out);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return bytes.toByteArray();
    }

    /** Relit ce qu'a produit toBytes. */
    public boolean fromBytes(byte[] bytes) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            read(in);
            return true;
        } catch (IOException e) {
            return false;
        }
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

    public int add(Block block, int count) {
        int added = 0;
        while (added < count && add(block)) {
            added++;
        }
        return added;
    }

    /** Combien de blocs de ce type peuvent encore entrer. */
    public int roomFor(Block block) {
        int room = 0;
        for (int i = 0; i < SIZE; i++) {
            if (counts[i] == 0) {
                room += MAX_STACK;
            } else if (blocks[i] == block) {
                room += MAX_STACK - counts[i];
            }
        }
        return room;
    }

    /** Vide tout l'inventaire. */
    public void clear() {
        for (int i = 0; i < SIZE; i++) {
            set(i, null, 0);
        }
    }

    /** Une copie indépendante. */
    public Inventory copy() {
        Inventory copy = new Inventory();
        copy.fromBytes(toBytes());
        return copy;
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
