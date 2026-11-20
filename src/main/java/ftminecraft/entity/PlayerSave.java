package ftminecraft.entity;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class PlayerSave {
    
    private static final int MAGIC = 0x46544D50;
    private static final int VERSION = 1;
    private static final double MAX_COORDINATE = 1.0e9;

    /** Ce qu'on retrouve au lancement suivant, en plus de l'inventaire. */
    public record State(double x, double y, double z, float yaw, float pitch, boolean flying, boolean noclip) {}

    private final Path file;

    public PlayerSave(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    /** Écrit l'état et l'inventaire. */
    public boolean save(State state, Inventory inventory) {
        // Écriture à côté puis remplacement d'un coup
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeDouble(state.x());
                out.writeDouble(state.y());
                out.writeDouble(state.z());
                out.writeFloat(state.yaw());
                out.writeFloat(state.pitch());
                out.writeBoolean(state.flying());
                out.writeBoolean(state.noclip());
                inventory.write(out);
            }
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            System.err.println("[ft_minecraft] Sauvegarde du joueur impossible : " + e);
            return false;
        }
    }

    /**
     * Relit la sauvegarde et remplit l'inventaire.
     */
    public State load(Inventory inventory) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("format inconnu");
            }
            State state = new State(in.readDouble(), in.readDouble(), in.readDouble(),
                    in.readFloat(), in.readFloat(), in.readBoolean(), in.readBoolean());
            if (!valid(state)) {
                throw new IOException("position invalide");
            }
            inventory.read(in);
            return state;
        } catch (IOException e) {
            System.err.println("[ft_minecraft] Lecture de " + file + " impossible, joueur remis à zéro : " + e);
            return null;
        }
    }

    private static boolean valid(State s) {
        return Double.isFinite(s.x()) && Double.isFinite(s.y()) && Double.isFinite(s.z())
                && Float.isFinite(s.yaw()) && Float.isFinite(s.pitch())
                && Math.abs(s.x()) <= MAX_COORDINATE && Math.abs(s.z()) <= MAX_COORDINATE
                && s.y() >= -64 && s.y() <= 512;
    }
}
