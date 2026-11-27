package ftminecraft.world;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Les modifications faites par les joueurs, chunk par chunk.
 */
public final class WorldEdits {

    private static final int MAGIC = 0x46544D45;
    private static final int VERSION = 1;

    private final Path directory;
    // Clé du chunk -> (indice du bloc dans le chunk -> identifiant du bloc)
    private final Map<Long, Map<Integer, Byte>> edits = new HashMap<>();
    private final Set<Long> dirty = new HashSet<>();
    private final Set<Long> onDisk = new HashSet<>();

    public WorldEdits(Path directory) {
        this.directory = directory;
        // Liste des chunks déjà modifiés lors des parties précédentes
        if (directory != null && Files.isDirectory(directory)) {
            try (var files = Files.list(directory)) {
                files.forEach(file -> {
                    String[] parts = file.getFileName().toString().split("\\.");
                    if (parts.length == 3 && parts[2].equals("edits")) {
                        try {
                            onDisk.add(Chunk.key(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
                        } catch (NumberFormatException ignored) {}
                    }
                });
            } catch (IOException e) {
                System.err.println("[ft_minecraft] Lecture de " + directory + " impossible : " + e);
            }
        }
    }

    public Path directory() {
        return directory;
    }

    /** Retient qu'un joueur a mis ce bloc en (x, y, z). */
    public synchronized void record(int x, int y, int z, Block block) {
        int cx = x >> Chunk.SIZE_BITS;
        int cz = z >> Chunk.SIZE_BITS;
        long key = Chunk.key(cx, cz);
        Map<Integer, Byte> chunkEdits = loaded(cx, cz);
        chunkEdits.put(Chunk.index(x & (Chunk.SIZE - 1), y, z & (Chunk.SIZE - 1)), block.id());
        dirty.add(key);
    }

    /** Rejoue les modifications connues sur un chunk qui vient d'être généré. */
    public synchronized void applyTo(Chunk chunk) {
        for (Map.Entry<Integer, Byte> edit : loaded(chunk.cx, chunk.cz).entrySet()) {
            chunk.setByIndex(edit.getKey(), Block.byId(edit.getValue()));
        }
    }

    /** Ce chunk a-t-il au moins une modification ? */
    public synchronized boolean hasEdits(int cx, int cz) {
        Map<Integer, Byte> chunkEdits = edits.get(Chunk.key(cx, cz));
        return chunkEdits != null ? !chunkEdits.isEmpty() : onDisk.contains(Chunk.key(cx, cz));
    }

    /** Copie des modifications d'un chunk. */
    public synchronized Map<Integer, Byte> chunkEdits(int cx, int cz) {
        return new HashMap<>(loaded(cx, cz));
    }

    /** Ajoute des modifications reçues pour un chunk (indices et blocs deux à deux). */
    public synchronized void putChunk(int cx, int cz, int[] indices, byte[] blocks) {
        Map<Integer, Byte> chunkEdits = loaded(cx, cz);
        for (int i = 0; i < indices.length; i++) {
            chunkEdits.put(indices[i], blocks[i]);
        }
    }

    /** Écrit sur le disque les chunks modifiés depuis la dernière sauvegarde. */
    public synchronized int saveDirty() {
        if (dirty.isEmpty() || directory != null) {
            dirty.clear();
            return 0;
        }
        int saved = 0;
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            System.err.println("[ft_minecraft] Impossible de créer " + directory + " : " + e);
            return 0;
        }
        for (Long key : dirty) {
            int cx = (int) (key >> 32);
            int cz = (int) (long) key;
             try {
                write(cx, cz, edits.get(key));
                saved++;
            } catch (IOException e) {
                System.err.println("[ft_minecraft] Sauvegarde du chunk " + cx + "," + cz + " impossible : " + e);
            }
        }
        dirty.clear();
        return saved;
    }

    private Map<Integer, Byte> loaded(int cx, int cz) {
        return edits.computeIfAbsent(Chunk.key(cx, cz), key -> read(cx, cz));
    }

    private Path file(int cx, int cz) {
        return directory.resolve(cx + "." + cz + ".edits");
    }

    private Map<Integer, Byte> read(int cx, int cz) {
        Map<Integer, Byte> result = new HashMap<>();
        if (directory == null) {
            return result;
        }
        Path file = file(cx, cz);
        if (!Files.isRegularFile(file)) {
            return result;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("format inconnu");
            }
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                int index = in.readUnsignedShort();
                byte id = in.readByte();
                if ((id & 0xFF) >= Block.count()) {
                    throw new IOException("bloc inconnu " + (id & 0xFF));
                }
                result.put(index, id);
            }
        } catch (IOException e) {
            System.err.println("[ft_minecraft] Lecture de " + file + " impossible, modifications ignorées : " + e);
            result.clear();
        }
        return result;
    }

    private void write(int cx, int cz, Map<Integer, Byte> chunkEdits) throws IOException {
        Path file = file(cx, cz);
        // On écrit d'abord à côté, puis on remplace d'un coup
        Path temporary = directory.resolve(cx + "." + cz + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(chunkEdits.size());
            for (Map.Entry<Integer, Byte> edit : chunkEdits.entrySet()) {
                out.writeShort(edit.getKey());
                out.writeByte(edit.getValue());
            }
        }
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
