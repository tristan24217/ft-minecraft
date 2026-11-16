package ftminecraft.client;

import ftminecraft.client.render.WorldRenderer;
import ftminecraft.engine.Input;
import ftminecraft.engine.Window;
import ftminecraft.entity.Player;
import ftminecraft.world.World;
import ftminecraft.world.gen.Biome;
import ftminecraft.world.gen.TerrainGenerator;
import org.joml.Vector3f;
import org.lwjgl.Version;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.GL_SHADING_LANGUAGE_VERSION;

/** Boucle principale du client. */
public final class Game {

    private static final String TITLE = "ft_minecraft";
    private static final float MOUSE_SENSITIVITY = 0.0022f;
    private static final float KEY_LOOK_SPEED = (float) Math.toRadians(100);
    /** Distance de rendu en blocs. */
    private static final int RENDER_DISTANCE = 260;
    private static final Vector3f SKY_COLOR = new Vector3f(0.55f, 0.75f, 0.95f);
    private static final float BASE_FOV = 70f;
    private static final float SPRINT_FOV = 80f;

    /** Options de lancement. */
    public record Options(long maxFrames, boolean screenshotAtEnd, double startX, double startY, double startZ,
                          double autoFlySpeed, long seed) {}

    private final Options options;

    private Window window;
    private Input input;
    private WorldRenderer worldRenderer;
    private ChunkStreamer streamer;
    private final World world = new World();
    private final Camera camera = new Camera();
    private TerrainGenerator generator;
    private final Player player = new Player();
    private final Player.Controls controls = new Player.Controls();

    private boolean screenshotRequested;
    private double lastFps;
    private double lastFrameMs;
    private float fov = BASE_FOV;

    public Game(Options options) {
        this.options = options;
    }

    public void run() {
        init();

        long frames = 0;
        double last = glfwGetTime();
        double statTimer = 0;
        int statFrames = 0;

        while (!window.shouldClose()) {
            double now = glfwGetTime();
            float dt = (float) Math.min(now - last, 0.1);
            statTimer += now - last;
            last = now;

            boolean lastFrame = options.maxFrames() > 0 && frames + 1 >= options.maxFrames();
            if (lastFrame && options.screenshotAtEnd()) {
                screenshotRequested = true;
            }

            window.pollEvents();
            update(dt);
            streamer.update(camera.position.x, camera.position.z);
            if (!window.isMinimized()) {
                render();
                if (screenshotRequested) {
                    saveScreenshot();
                    screenshotRequested = false;
                }
            }
            input.endFrame();
            window.swapBuffers();

            statFrames++;
            if (statTimer >= 0.5) {
                lastFps = statFrames / statTimer;
                lastFrameMs = 1000.0 * statTimer / statFrames;
                updateTitle();
                statTimer = 0;
                statFrames = 0;
            }

            frames++;
            if (lastFrame) {
                System.out.println(statsLine());
                window.requestClose();
            }
        }
    }

    private void init() {
        window = new Window(TITLE, 1920, 1080);
        input = new Input(window.handle());
        logEnvironment();

        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
        glFrontFace(GL_CCW);

        worldRenderer = new WorldRenderer();
        generator = new TerrainGenerator(options.seed());
        System.out.println("[ft_minecraft] Graine   : " + generator.seed());
        streamer = new ChunkStreamer(world, generator, worldRenderer, RENDER_DISTANCE);

        placePlayerOnGround(options.startX(), options.startZ());
        if (options.autoFlySpeed() > 0) { // le vol automatique traverse tout.
            player.setFlying(true);
            player.setNoclip(true);
            player.position.y += 13;
        }
        camera.rotate(0f, (float) Math.toRadians(-15));
        followPlayer();

        if (!Double.isNaN(options.startY())) {
            camera.position.y = options.startY();
        }

        System.out.println("[ft_minecraft] Commandes : ZQSD déplacer | Espace sauter/nager | Ctrl sprint"
                + " | F vol (Espace/Maj monter/descendre) | B turbo x10 en vol (test)"
                + " | N traverser les blocs en vol (test) | 1 à 8 = aller au biome le plus proche"
                + " | clic = capturer la souris | flèches = regarder | Échap = libérer la souris puis quitter"
                + " | V vsync | F2 capture d'écran | F3 stats dans le terminal | F11 plein écran");
    }

    /**
     * Pose le joueur sur le sol en (x, z). S'il tombe dans un arbre, la physique le fera remonter.
     */
    private void placePlayerOnGround(double x, double z) {
        int ground = generator.height((int) Math.floor(x), (int) Math.floor(z));
        player.teleport(x, Math.max(ground, TerrainGenerator.SEA_LEVEL) + 1.0, z);
    }

    /** La caméra est à la hauteur des yeux du joueur. */
    private void followPlayer() {
        camera.position.set(player.position.x, player.eyeY(), player.position.z);
    }

    /** Place la caméra au biome demandé le plus proche */
    private void teleportToBiome(Biome biome) {
        int x = (int) Math.floor(player.position.x);
        int z = (int) Math.floor(player.position.z);
        int[] target = generator.findNearest(biome, x, z);
        if (target == null) {
            System.out.println("[ft_minecraft] Aucun biome « " + biome.label + " » trouvé à proximité");
            return;
        }
        placePlayerOnGround(target[0] + 0.5, target[1] + 0.5);
        System.out.println("[ft_minecraft] Biome ' " + biome.label + " ' en " + target[0] + ", " + target[1]);
    }

    private Biome currentBiome() {
        return generator.biomeAt((int) Math.floor(camera.position.x), (int) Math.floor(camera.position.z));
    }

    private void logEnvironment() {
        String renderer = glGetString(GL_RENDERER);
        System.out.println("[ft_minecraft] Java     : " + System.getProperty("java.version")
                + " (" + System.getProperty("java.vendor") + ") sur "
                + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        System.out.println("[ft_minecraft] LWJGL    : " + Version.getVersion());
        System.out.println("[ft_minecraft] OpenGL   : " + glGetString(GL_VERSION));
        System.out.println("[ft_minecraft] GLSL     : " + glGetString(GL_SHADING_LANGUAGE_VERSION));
        System.out.println("[ft_minecraft] Fabricant: " + glGetString(GL_VENDOR));
        System.out.println("[ft_minecraft] GPU      : " + renderer);
        System.out.println("[ft_minecraft] Fenêtre  : " + window.width() + "x" + window.height());

        String lower = renderer == null ? "" : renderer.toLowerCase(Locale.ROOT);
        if (lower.contains("llvmpipe") || lower.contains("softpipe") || lower.contains("swiftshader")) {
            System.out.println("[ft_minecraft] ATTENTION : rendu logiciel (CPU), pas d'accélération GPU."
                    + " Les performances seront très mauvaises.");
        }
    }

    private void update(float dt) {
        if (input.wasPressed(GLFW_KEY_ESCAPE)) {
            if (input.isCaptured()) {
                input.setCaptured(false);
            } else {
                window.requestClose();
            }
        }
        if (input.leftClicked() && !input.isCaptured()) {
            input.setCaptured(true);
        }
        if (input.wasPressed(GLFW_KEY_V)) {
            window.toggleVsync();
            System.out.println("[ft_minecraft] vsync " + (window.vsync() ? "activée" : "désactivée"));
        }
        if (input.wasPressed(GLFW_KEY_F3)) {
            System.out.println(statsLine());
        }
        if (input.wasPressed(GLFW_KEY_F11)) {
            window.toggleFullscreen();
        }
        if (input.wasPressed(GLFW_KEY_F2)) {
            screenshotRequested = true;
        }
        // Un biome par chiffre sur le clavier.
        Biome[] biomes = Biome.values();
        for (int i = 0; i < biomes.length; i++) {
            if (input.wasPressed(GLFW_KEY_1 + i)) {
                teleportToBiome(biomes[i]);
            }
        }

        // Capture de la souris ou flèches du clavier en secours.
        float yaw = input.mouseDeltaX() * MOUSE_SENSITIVITY;
        float pitch = -input.mouseDeltaY() * MOUSE_SENSITIVITY;
        if (input.isDown(GLFW_KEY_RIGHT)) yaw += KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_LEFT)) yaw -= KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_UP)) pitch += KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_DOWN)) pitch -= KEY_LOOK_SPEED * dt;
        camera.rotate(yaw, pitch);

        if (input.wasPressed(GLFW_KEY_F)) {
            player.setFlying(!player.isFlying());
            System.out.println("[ft_minecraft] vol " + (player.isFlying() ? "activé" : "désactivé"));
        }
        if (input.wasPressed(GLFW_KEY_N)) {
            player.setNoclip(!player.isNoclip());
            System.out.println("[ft_minecraft] traversée des blocs en vol "
                    + (player.isNoclip() ? "activée" : "désactivée"));
        }

        // Déplacement avec ZQSD et WASD.
        controls.forward = (input.isDown(GLFW_KEY_W) ? 1 : 0) - (input.isDown(GLFW_KEY_S) ? 1 : 0);
        controls.right = (input.isDown(GLFW_KEY_D) ? 1 : 0) - (input.isDown(GLFW_KEY_A) ? 1 : 0);
        controls.yaw = camera.yaw();
        controls.jump = input.isDown(GLFW_KEY_SPACE);
        controls.descend = input.isDown(GLFW_KEY_LEFT_SHIFT);
        controls.sprint = input.isDown(GLFW_KEY_LEFT_CONTROL);
        controls.boost = input.isDown(GLFW_KEY_B);
        player.update(world, controls, dt);
        boolean sprinting = controls.sprint && (controls.forward != 0 || controls.right != 0);
        float targetFov = sprinting ? SPRINT_FOV : BASE_FOV;
        fov += (targetFov - fov) * Math.min(1f, dt * 10f); // transition douce
        camera.setFov(fov);

        // Vol automatique (option --fly) : avance vers +X quelle que soit la direction du regard.
        player.position.x += options.autoFlySpeed() * dt;
        followPlayer();
    }

    private String playerState() {
        if (player.isFlying()) return player.isNoclip() ? "vol (traverse les blocs)" : "vol";
        if (player.isSwimming()) return "nage";
        return player.isOnGround() ? "au sol" : "en l'air";
    }

    private void render() {
        glViewport(0, 0, window.width(), window.height());
        glClearColor(SKY_COLOR.x, SKY_COLOR.y, SKY_COLOR.z, 1f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        float aspect = (float) window.width() / window.height();
        worldRenderer.render(camera, aspect, SKY_COLOR, RENDER_DISTANCE);
    }

    private void updateTitle() {
        window.setTitle(String.format(Locale.ROOT,
                "%s | %.0f FPS (%.2f ms) | vsync %s | %s | %s | chunks %d/%d | %d triangles | pos %.1f %.1f %.1f | regard %.0f° %.0f°",
                TITLE, lastFps, lastFrameMs, window.vsync() ? "on" : "off", currentBiome().label, playerState(),
                worldRenderer.drawnChunks(), streamer.loadedChunks(), worldRenderer.drawnTriangles(),
                player.position.x, player.position.y, player.position.z,
                camera.yawDegrees(), camera.pitchDegrees()));
    }

    /** Statistiques de la fenêtre. */
    private String statsLine() {
        return String.format(Locale.ROOT,
                "[ft_minecraft] %.0f FPS (%.2f ms) | vsync %s | %dx%d | chunks : %d dessinés, %d maillés,"
                        + " %d chargés | en cours : %d générations, %d maillages, %d envois GPU en attente"
                        + " | envoi GPU moyen %.0f µs | %d triangles dessinés | pos %.1f %.1f %.1f | biome %s | %s",
                lastFps, lastFrameMs, window.vsync() ? "on" : "off", window.width(), window.height(),
                worldRenderer.drawnChunks(), worldRenderer.meshCount(), streamer.loadedChunks(),
                streamer.generatingCount(), streamer.meshingCount(), streamer.uploadBacklog(),
                streamer.averageUploadMicros(), worldRenderer.drawnTriangles(),
                player.position.x, player.position.y, player.position.z, currentBiome().label, playerState());
    }

    /** Lit le framebuffer courant et l'enregistre. */
    private void saveScreenshot() {
        int w = window.width();
        int h = window.height();
        ByteBuffer pixels = MemoryUtil.memAlloc(w * h * 4);
        try {
            glPixelStorei(GL_PACK_ALIGNMENT, 1);
            glReadBuffer(GL_BACK);
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);

            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = (y * w + x) * 4;
                    int rgb = ((pixels.get(i) & 0xFF) << 16) | ((pixels.get(i + 1) & 0xFF) << 8) | (pixels.get(i + 2) & 0xFF);
                    image.setRGB(x, h - 1 - y, rgb); 
                }
            }
            File dir = new File("screenshots");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                System.err.println("[ft_minecraft] Impossible de créer le dossier screenshots");
                return;
            }
            File file = new File(dir, "ft_minecraft_"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS")) + ".png");
            ImageIO.write(image, "png", file);
            System.out.println("[ft_minecraft] Capture enregistrée : " + file.getPath());
        } catch (Exception e) {
            System.err.println("[ft_minecraft] Capture d'écran impossible : " + e);
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    /** Libère les ressources. */
    public void shutdown() {
        try {
            if (streamer != null) streamer.shutdown();
            if (worldRenderer != null) worldRenderer.delete();
            if (input != null) input.destroy();
        } catch (Throwable t) {
            System.err.println("[ft_minecraft] Erreur pendant la libération des ressources : " + t);
        } finally {
            if (window != null) window.destroy();
        }
    }
}
