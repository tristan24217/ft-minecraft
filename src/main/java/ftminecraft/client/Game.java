package ftminecraft.client;

import ftminecraft.engine.Input;
import ftminecraft.engine.Mesh;
import ftminecraft.engine.ShaderProgram;
import ftminecraft.engine.Window;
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

    private static final Vector3f SKY_COLOR = new Vector3f(0.55f, 0.75f, 0.95f);
    private static final Vector3f SUN_DIRECTION = new Vector3f(0.45f, 0.8f, 0.35f).normalize();

    private final long maxFrames;
    private final boolean screenshotAtEnd;

    private Window window;
    private Input input;
    private ShaderProgram terrainShader;
    private Mesh demoMesh;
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

        terrainShader = new ShaderProgram("/shaders/terrain.vert", "/shaders/terrain.frag");
        demoMesh = DemoScene.build();

        float center = DemoScene.SIZE / 2f;
        camera.position.set(center, DemoScene.height((int) center, (int) center) + 12f, center);
        camera.rotate(0f, (float) Math.toRadians(-15));

        System.out.println("[ft_minecraft] Commandes : ZQSD déplacer | Espace/Maj monter/descendre | Ctrl sprint"
                + " | clic = capturer la souris | flèches = regarder | Échap = libérer la souris puis quitter"
                + " | V vsync | F2 capture d'écran | F3 stats dans le terminal | F11 plein écran");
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

        // Souris + flèches du clavier au cas où.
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
        terrainShader.bind();
        terrainShader.setMat4("uViewProjection", camera.viewProjection(aspect));
        terrainShader.setVec3("uSunDirection", SUN_DIRECTION);
        terrainShader.setVec3("uCameraPos", camera.position);
        terrainShader.setVec3("uFogColor", SKY_COLOR);
        terrainShader.setFloat("uFogStart", 90f);
        terrainShader.setFloat("uFogEnd", 220f);
        demoMesh.draw();
    }

    private void updateTitle() {
        window.setTitle(String.format(Locale.ROOT,
                "%s | %.0f FPS (%.2f ms) | vsync %s | %d triangles | pos %.1f %.1f %.1f | regard %.0f° %.0f°",
                TITLE, lastFps, lastFrameMs, window.vsync() ? "on" : "off", demoMesh.triangleCount(),
                camera.position.x, camera.position.y, camera.position.z,
                camera.yawDegrees(), camera.pitchDegrees()));
    }

    /** Statistiques du jeu sur une ligne */
    private String statsLine() {
        return String.format(Locale.ROOT,
                "[ft_minecraft] %.0f FPS (%.2f ms) | vsync %s | %dx%d | %d triangles",
                lastFps, lastFrameMs, window.vsync() ? "on" : "off",
                window.width(), window.height(), demoMesh.triangleCount());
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

    /** Libère les ressources */
    public void shutdown() {
        try {
            if (demoMesh != null) demoMesh.delete();
            if (terrainShader != null) terrainShader.delete();
            if (input != null) input.destroy();
        } catch (Throwable t) {
            System.err.println("[ft_minecraft] Erreur pendant la libération des ressources : " + t);
        } finally {
            if (window != null) window.destroy();
        }
    }
}
