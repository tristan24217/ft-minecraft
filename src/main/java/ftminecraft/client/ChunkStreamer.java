package ftminecraft.client;

import ftminecraft.client.render.ChunkMesher;
import ftminecraft.client.render.WorldRenderer;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;
import ftminecraft.world.WorldEdits;
import ftminecraft.world.gen.TerrainGenerator;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Charge et décharge les chunks autour du joueur, sans bloquer l'affichage.
 */
public final class ChunkStreamer {

    /** Temps maximal passé par image à envoyer des maillages au GPU. */
    private static final long UPLOAD_BUDGET_NANOS = 3_000_000L;

    private record MeshResult(Chunk chunk, int revision, int[] vertices, int vertexCount, int opaqueCount,
                              int cubeCount) {}

    private final World world;
    private final TerrainGenerator generator;
    private final WorldEdits edits;
    private final WorldRenderer renderer;

    private final int renderRadius; // chunks affichés
    private final int loadRadius;
    private final int unloadRadius;
    private long uploadNanos;
    private int uploadCount;
    private final int[] offsets;

    private final ExecutorService workers;
    private final int maxInFlight;
    private final ThreadLocal<ChunkMesher> meshers = ThreadLocal.withInitial(ChunkMesher::new);
    private final ConcurrentLinkedQueue<Chunk> generated = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<MeshResult> meshedResults = new ConcurrentLinkedQueue<>();

    // État géré par le thread principal uniquement.
    private final Set<Long> generating = new HashSet<>(); // génération en cours
    private final Set<Long> meshing = new HashSet<>();    // maillage en cours
    private final Set<Long> meshed = new HashSet<>();     // maillage à jour sur le GPU
    private int centerX = Integer.MIN_VALUE;
    private int centerZ = Integer.MIN_VALUE;
    private boolean workLeft = true;

    public ChunkStreamer(World world, TerrainGenerator generator, WorldEdits edits, WorldRenderer renderer, int renderDistanceBlocks) {
        this.world = world;
        this.generator = generator;
        this.edits = edits;
        this.renderer = renderer;

        renderRadius = (renderDistanceBlocks + Chunk.SIZE - 1) / Chunk.SIZE + 1;
        loadRadius = renderRadius + 1;
        unloadRadius = loadRadius + 2;
        offsets = diskOffsets(loadRadius);

        int threads = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() - 2));
        maxInFlight = threads * 4;
        AtomicInteger counter = new AtomicInteger();
        workers = Executors.newFixedThreadPool(threads, task -> {
            Thread thread = new Thread(task, "chunk-worker-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Toutes les positions (dx, dz) à moins de radius chunks, triées par distance croissante. */
    private static int[] diskOffsets(int radius) {
        long[] sorted = new long[(2 * radius + 1) * (2 * radius + 1)];
        int n = 0;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int d2 = dx * dx + dz * dz;
                if (d2 <= radius * radius) {
                    sorted[n++] = ((long) d2 << 32) | ((long) (dx & 0xFFFF) << 16) | (dz & 0xFFFF);
                }
            }
        }
        Arrays.sort(sorted, 0, n);
        int[] result = new int[n * 2];
        for (int i = 0; i < n; i++) {
            result[i * 2] = (short) (sorted[i] >> 16);
            result[i * 2 + 1] = (short) sorted[i];
        }
        return result;
    }

    /** À appeler à chaque image avec la position du joueur. */
    public void update(double playerX, double playerZ) {
        int cx = Math.floorDiv((int) Math.floor(playerX), Chunk.SIZE);
        int cz = Math.floorDiv((int) Math.floor(playerZ), Chunk.SIZE);
        if (cx != centerX || cz != centerZ) {
            centerX = cx;
            centerZ = cz;
            unloadFarChunks();
            workLeft = true;
        }

        collectGenerated();
        uploadMeshes();
        if (workLeft) {
            schedule();
        }
    }

    private boolean withinRadius(int cx, int cz, int radius) {
        long dx = (long) cx - centerX;
        long dz = (long) cz - centerZ;
        return dx * dx + dz * dz <= (long) radius * radius;
    }

    private void unloadFarChunks() {
        Iterator<Chunk> it = world.chunks().iterator();
        while (it.hasNext()) {
            Chunk chunk = it.next();
            if (!withinRadius(chunk.cx, chunk.cz, unloadRadius)) {
                it.remove();
                renderer.removeMesh(chunk.key());
                meshed.remove(chunk.key());
            }
        }
    }

    private void collectGenerated() {
        Chunk chunk;
        while ((chunk = generated.poll()) != null) {
            generating.remove(chunk.key());
            if (withinRadius(chunk.cx, chunk.cz, unloadRadius)) {
                edits.applyTo(chunk);
                world.put(chunk);
                workLeft = true;
            }
        }
    }

    private void uploadMeshes() {
        long deadline = System.nanoTime() + UPLOAD_BUDGET_NANOS;
        MeshResult result;
        while ((result = meshedResults.poll()) != null) {
            Chunk chunk = result.chunk();
            meshing.remove(chunk.key());
            // On ignore le résultat si le chunk a été déchargé entre-temps.
            if (world.chunk(chunk.cx, chunk.cz) != chunk) {
                // Le chunk a été déchargé entre temps.
            }
            else if (result.revision() != chunk.revision()) {
                // Le chunk, ou le bord d'un voisin, a changé pendant le maillage, il sera refait.
                workLeft = true;
            } else {
                long start = System.nanoTime();
                renderer.setMesh(chunk, result.vertices(), result.vertexCount(), result.opaqueCount(),
                        result.cubeCount());
                uploadNanos += System.nanoTime() - start;
                uploadCount++;
                meshed.add(chunk.key());
            }
            if (System.nanoTime() > deadline) {
                break;
            }
        }
    }

    /** Lance les générations et maillages manquants, en commençant par les chunks les plus proches. */
    private void schedule() {
        boolean missing = false;
        for (int i = 0; i < offsets.length; i += 2) {
            if (generating.size() >= maxInFlight && meshing.size() >= maxInFlight) {
                missing = true;
                break;
            }
            int cx = centerX + offsets[i];
            int cz = centerZ + offsets[i + 1];
            long key = Chunk.key(cx, cz);
            Chunk chunk = world.chunk(cx, cz);

            if (chunk == null) {
                missing = true;
                if (generating.size() < maxInFlight && generating.add(key)) {
                    submitGeneration(cx, cz);
                }
            } else if (!meshed.contains(key) && withinRadius(cx, cz, renderRadius)) {
                missing = true;
                if (meshing.size() < maxInFlight && !meshing.contains(key)) {
                    Chunk xPos = world.chunk(cx + 1, cz);
                    Chunk xNeg = world.chunk(cx - 1, cz);
                    Chunk zPos = world.chunk(cx, cz + 1);
                    Chunk zNeg = world.chunk(cx, cz - 1);
                    if (xPos != null && xNeg != null && zPos != null && zNeg != null) {
                        meshing.add(key);
                        submitMeshing(chunk, xPos, xNeg, zPos, zNeg);
                    }
                }
            }
        }
        workLeft = missing || !generating.isEmpty() || !meshing.isEmpty() || !meshedResults.isEmpty();
    }

    private void submitGeneration(int cx, int cz) {
        workers.execute(() -> {
            try {
                generated.add(generator.generate(cx, cz));
            } catch (Throwable t) {
                System.err.println("[ft_minecraft] Génération du chunk " + cx + "," + cz + " impossible : " + t);
                t.printStackTrace();
            }
        });
    }

    private void submitMeshing(Chunk chunk, Chunk xPos, Chunk xNeg, Chunk zPos, Chunk zNeg) {
        int revision = chunk.revision();
        workers.execute(() -> {
            try {
                ChunkMesher mesher = meshers.get();
                mesher.build(chunk, xPos, xNeg, zPos, zNeg);
                int[] vertices = Arrays.copyOf(mesher.vertices(), mesher.vertexCount());
                meshedResults.add(new MeshResult(chunk, revision, vertices, vertices.length, mesher.opaqueCount(),
                        mesher.cubeCount()));
            } catch (Throwable t) {
                System.err.println("[ft_minecraft] Maillage du chunk " + chunk.cx + "," + chunk.cz
                        + " impossible : " + t);
            }
        });
    }

    /**
     * Remaillage du chunk après la modification d'un bloc.
     */
    public void blockChanged(int x, int z) {
        int cx = x >> Chunk.SIZE_BITS;
        int cz = z >> Chunk.SIZE_BITS;
        int localX = x & (Chunk.SIZE - 1);
        int localZ = z & (Chunk.SIZE - 1);
        invalidate(cx, cz);
        if (localX == 0) invalidate(cx - 1, cz);
        if (localX == Chunk.SIZE - 1) invalidate(cx + 1, cz);
        if (localZ == 0) invalidate(cx, cz - 1);
        if (localZ == Chunk.SIZE - 1) invalidate(cx, cz + 1);
        workLeft = true;
    }

    /** Tout un chunk a changé : lui et ses quatre voisins sont remaillés. */
    public void chunkChanged(int cx, int cz) {
        invalidate(cx, cz);
        invalidate(cx + 1, cz);
        invalidate(cx - 1, cz);
        invalidate(cx, cz + 1);
        invalidate(cx, cz - 1);
        workLeft = true;
    }

    private void invalidate(int cx, int cz) {
        Chunk chunk = world.chunk(cx, cz);
        if (chunk != null) {
            chunk.markModified();
            meshed.remove(chunk.key());
        }
    }

    public int loadedChunks() { return world.size(); }
    public int generatingCount() { return generating.size(); }
    public int meshingCount() { return meshing.size(); }
    public int uploadBacklog() { return meshedResults.size(); }

    public double averageUploadMicros() {
        double average = uploadCount == 0 ? 0 : uploadNanos / 1000.0 / uploadCount;
        uploadNanos = 0;
        uploadCount = 0;
        return average;
    }

    public void shutdown() {
        workers.shutdownNow();
    }
}
