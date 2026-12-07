package ftminecraft.engine;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.system.MemoryUtil.NULL;

public final class Window {

    private long handle = NULL;
    private int fbWidth;
    private int fbHeight;
    private boolean vsync = true;
    private boolean fullscreen;
    private boolean shrunk;
    private boolean glfwReady;

    // Géométrie mémorisée pour revenir du plein écran.
    private int savedX, savedY, savedW, savedH;

    public Window(String title, int wantedWidth, int wantedHeight) {
        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) {
            throw new IllegalStateException("Impossible d'initialiser GLFW (pas de serveur d'affichage ?)");
        }
        glfwReady = true;

        // Adaptation de la fenêtre à l'écran.
        int width = wantedWidth;
        int height = wantedHeight;
        GLFWVidMode mode = primaryVideoMode();
        if (mode != null && (mode.width() <= wantedWidth || mode.height() <= wantedHeight)) {
            width = Math.max(640, (int) (mode.width() * 0.8));
            height = Math.max(360, (int) (mode.height() * 0.8));
            shrunk = true;
        }

        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);

        handle = glfwCreateWindow(width, height, title, NULL, NULL);
        if (handle == NULL) {
            throw new IllegalStateException("Impossible de créer la fenêtre (OpenGL 3.3 core requis)");
        }

        if (mode != null) {
            glfwSetWindowPos(handle, Math.max(0, (mode.width() - width) / 2), Math.max(0, (mode.height() - height) / 2));
        }

        glfwMakeContextCurrent(handle);
        GL.createCapabilities();
        glfwSwapInterval(1);

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            glfwGetFramebufferSize(handle, w, h);
            fbWidth = w.get(0);
            fbHeight = h.get(0);
        }
        glfwSetFramebufferSizeCallback(handle, (win, w, h) -> {
            fbWidth = w;
            fbHeight = h;
        });

        glfwShowWindow(handle);
    }

    private static GLFWVidMode primaryVideoMode() {
        long monitor = glfwGetPrimaryMonitor();
        return monitor == NULL ? null : glfwGetVideoMode(monitor);
    }

    public long handle() { return handle; }
    public int width() { return fbWidth; }
    public int height() { return fbHeight; }
    public boolean isMinimized() { return fbWidth == 0 || fbHeight == 0; }
    public boolean vsync() { return vsync; }
    public boolean isShrunk() { return shrunk; }
    public boolean shouldClose() { return glfwWindowShouldClose(handle); }
    public void requestClose() { glfwSetWindowShouldClose(handle, true); }
    public void pollEvents() { glfwPollEvents(); }
    public void swapBuffers() { glfwSwapBuffers(handle); }
    public void setTitle(String title) { glfwSetWindowTitle(handle, title); }

    public void toggleVsync() {
        vsync = !vsync;
        glfwSwapInterval(vsync ? 1 : 0);
    }

    public void toggleFullscreen() {
        long monitor = glfwGetPrimaryMonitor();
        GLFWVidMode mode = monitor == NULL ? null : glfwGetVideoMode(monitor);
        if (mode == null) {
            return;
        }
        if (!fullscreen) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer a = stack.mallocInt(1);
                IntBuffer b = stack.mallocInt(1);
                glfwGetWindowPos(handle, a, b);
                savedX = a.get(0);
                savedY = b.get(0);
                glfwGetWindowSize(handle, a, b);
                savedW = a.get(0);
                savedH = b.get(0);
            }
            glfwSetWindowMonitor(handle, monitor, 0, 0, mode.width(), mode.height(), mode.refreshRate());
        } else {
            glfwSetWindowMonitor(handle, NULL, savedX, savedY, savedW, savedH, GLFW_DONT_CARE);
        }
        fullscreen = !fullscreen;
        glfwSwapInterval(vsync ? 1 : 0);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            glfwGetFramebufferSize(handle, w, h);
            fbWidth = w.get(0);
            fbHeight = h.get(0);
        }
    }

    public void destroy() {
        if (handle != NULL) {
            glfwSetFramebufferSizeCallback(handle, null);
            glfwDestroyWindow(handle);
            handle = NULL;
        }
        if (glfwReady) {
            glfwTerminate();
            glfwReady = false;
        }
        GLFWErrorCallback previous = glfwSetErrorCallback(null);
        if (previous != null) {
            previous.free();
        }
    }
}
