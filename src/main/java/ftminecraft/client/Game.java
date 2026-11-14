package ftminecraft.client;

import ftminecraft.client.render.WorldRenderer;
import ftminecraft.engine.Input;
import ftminecraft.engine.Window;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;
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

/** Boucle principale du client */
public final class Game {

    private static final String TITLE = "ft_minecraft";

    private static final float FLY_SPEED = 20f;
    private static final float SPRINT_FACTOR = 2f;
    private static final float MOUSE_SENSITIVITY = 0.0022f;
    private static final float KEY_LOOK_SPEED = (float) Math.toRadians(100);

    // Monde provisoire de taille fixe.
    private static final int WORLD_RADIUS_CHUNKS = 12;
    private static final float FOG_START = 120f;
    private static final float FOG_END = 190f;

    private static final Vector3f SKY_COLOR = new Vector3f(0.55f, 0.75f, 0.95f);

    private final long maxFrames;
    private final boolean screenshotAtEnd;

    private Window window;
    private Input input;
    private WorldRenderer worldRenderer;
    private final World world = new World();
    private final Camera camera = new Camera();

    private boolean screenshotRequested;
    private double lastFps;
    private double lastFrameMs;

    public Game(long maxFrames, boolean screenshotAtEnd) {
        this.maxFrames = maxFrames;
        this.screenshotAtEnd = screenshotAtEnd;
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

            boolean lastFrame = maxFrames > 0 && frames + 1 >= maxFrames;
            if (lastFrame && screenshotAtEnd) {
                screenshotRequested = true;
            }

            window.pollEvents();
            update(dt);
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
        TerrainGenerator generator = new TerrainGenerator();
        buildWorld(generator);

        camera.position.set(0.5, generator.height(0, 0) + 12.0, 0.5);
        camera.rotate(0f, (float) Math.toRadians(-15));

        System.out.println("[ft_minecraft] Commandes : ZQSD déplacer | Espace/Maj monter/descendre | Ctrl sprint"
                + " | clic = capturer la souris | flèches = regarder | Échap = libérer la souris puis quitter"
                + " | V vsync | F2 capture d'écran | F3 stats dans le terminal | F11 plein écran");
    }

    /** Génère puis maille tout le monde d'un coup, en chronométrant les deux phases. */
    private void buildWorld(TerrainGenerator generator) {
        long t0 = System.nanoTime();
        for (int cz = -WORLD_RADIUS_CHUNKS; cz < WORLD_RADIUS_CHUNKS; cz++) {
            for (int cx = -WORLD_RADIUS_CHUNKS; cx < WORLD_RADIUS_CHUNKS; cx++) {
                world.put(generator.generate(cx, cz));
            }
        }
        long t1 = System.nanoTime();
        worldRenderer.buildAll(world);
        long t2 = System.nanoTime();

        int chunks = world.chunks().size();
        System.out.println(String.format(Locale.ROOT,
                "[ft_minecraft] Monde    : %d chunks (%d x %d blocs) | génération %.0f ms | maillage %.0f ms"
                        + " (%.2f ms/chunk) | %d triangles",
                chunks, 2 * WORLD_RADIUS_CHUNKS * Chunk.SIZE, 2 * WORLD_RADIUS_CHUNKS * Chunk.SIZE,
                (t1 - t0) / 1e6, (t2 - t1) / 1e6, (t2 - t1) / 1e6 / Math.max(1, chunks),
                worldRenderer.triangleCount()));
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

        // Vu avec la souris ou flèches du clavier au cas où.
        float yaw = input.mouseDeltaX() * MOUSE_SENSITIVITY;
        float pitch = -input.mouseDeltaY() * MOUSE_SENSITIVITY;
        if (input.isDown(GLFW_KEY_RIGHT)) yaw += KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_LEFT)) yaw -= KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_UP)) pitch += KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_DOWN)) pitch -= KEY_LOOK_SPEED * dt;
        camera.rotate(yaw, pitch);

        // Déplacement avec ZQSD ou WASD.
        float forward = 0, right = 0, up = 0;
        if (input.isDown(GLFW_KEY_W)) forward += 1;
        if (input.isDown(GLFW_KEY_S)) forward -= 1;
        if (input.isDown(GLFW_KEY_D)) right += 1;
        if (input.isDown(GLFW_KEY_A)) right -= 1;
        if (input.isDown(GLFW_KEY_SPACE)) up += 1;
        if (input.isDown(GLFW_KEY_LEFT_SHIFT)) up -= 1;

        float horizontal = (float) Math.sqrt(forward * forward + right * right);
        if (horizontal > 1f) {
            forward /= horizontal;
            right /= horizontal;
        }
        float speed = FLY_SPEED * (input.isDown(GLFW_KEY_LEFT_CONTROL) ? SPRINT_FACTOR : 1f) * dt;
        camera.move(forward * speed, right * speed, up * speed);
    }

    private void render() {
        glViewport(0, 0, window.width(), window.height());
        glClearColor(SKY_COLOR.x, SKY_COLOR.y, SKY_COLOR.z, 1f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        float aspect = (float) window.width() / window.height();
        worldRenderer.render(camera, aspect, SKY_COLOR, FOG_START, FOG_END);
    }

    private void updateTitle() {
        window.setTitle(String.format(Locale.ROOT,
                "%s | %.0f FPS (%.2f ms) | vsync %s | %d chunks | %d triangles | pos %.1f %.1f %.1f | regard %.0f° %.0f°",
                TITLE, lastFps, lastFrameMs, window.vsync() ? "on" : "off",
                worldRenderer.chunkCount(), worldRenderer.triangleCount(),
                camera.position.x, camera.position.y, camera.position.z,
                camera.yawDegrees(), camera.pitchDegrees()));
    }

    /** Statistiques de la fenêtre */
    private String statsLine() {
        return String.format(Locale.ROOT,
                "[ft_minecraft] %.0f FPS (%.2f ms) | vsync %s | %dx%d | %d chunks | %d triangles",
                lastFps, lastFrameMs, window.vsync() ? "on" : "off",
                window.width(), window.height(), worldRenderer.chunkCount(), worldRenderer.triangleCount());
    }

    /** Lit le framebuffer courant et l'enregistre */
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
            if (worldRenderer != null) worldRenderer.delete();
            if (input != null) input.destroy();
        } catch (Throwable t) {
            System.err.println("[ft_minecraft] Erreur pendant la libération des ressources : " + t);
        } finally {
            if (window != null) window.destroy();
        }
    }
}
