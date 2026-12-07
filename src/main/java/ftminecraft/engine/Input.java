package ftminecraft.engine;

import static org.lwjgl.glfw.GLFW.*;

public final class Input {

    private final long window;
    private final boolean[] down = new boolean[GLFW_KEY_LAST + 1];
    private final boolean[] pressed = new boolean[GLFW_KEY_LAST + 1];
    private boolean textMode;
    private final StringBuilder typed = new StringBuilder();
    private final boolean[] textKeys = new boolean[GLFW_KEY_LAST + 1];

    private double lastX, lastY;
    private double deltaX, deltaY;
    private boolean hasLastPos;
    private boolean captured;
    private boolean leftClicked;
    private boolean rightClicked;
    private boolean leftDown;
    private boolean rightDown;
    private double scroll;

    public Input(long window) {
        this.window = window;

        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> {
            if (key < 0 || key > GLFW_KEY_LAST) {
                return;
            }
            boolean functionKey = key >= GLFW_KEY_F1 && key <= GLFW_KEY_F25;
            if (textMode && !functionKey) {
                if (action == GLFW_PRESS || action == GLFW_REPEAT) {
                    textKeys[key] = true;
                } else if (action == GLFW_RELEASE) {
                    down[key] = false;
                }
            } else if (action == GLFW_PRESS) {
                down[key] = true;
                pressed[key] = true;
            } else if (action == GLFW_RELEASE) {
                down[key] = false;
            }
        });

        glfwSetCharCallback(window, (win, codepoint) -> {
            if (textMode) {
                typed.appendCodePoint(codepoint);
            }
        });

        glfwSetCursorPosCallback(window, (win, x, y) -> {
            if (hasLastPos) {
                deltaX += x - lastX;
                deltaY += y - lastY;
            }
            lastX = x;
            lastY = y;
            hasLastPos = true;
        });

        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> {
            boolean press = action == GLFW_PRESS;
            if (button == GLFW_MOUSE_BUTTON_LEFT) {
                leftDown = press;
                leftClicked |= press;
            } else if (button == GLFW_MOUSE_BUTTON_RIGHT) {
                rightDown = press;
                rightClicked |= press;
            }
        });

        glfwSetScrollCallback(window, (win, dx, dy) -> scroll += dy);

        glfwSetWindowFocusCallback(window, (win, focused) -> {
            if (!focused) {
                java.util.Arrays.fill(down, false);
                leftDown = false;
                rightDown = false;
            }
        });
    }

    public boolean isDown(int key) { return down[key]; }

    public boolean wasPressed(int key) { return pressed[key]; }

    public boolean leftClicked() { return leftClicked; }
    public boolean rightClicked() { return rightClicked; }

    /** Bouton maintenu. */
    public boolean isLeftDown() { return leftDown; }
    public boolean isRightDown() { return rightDown; }

    /** Crans de molette depuis la dernière image. */
    public int scrollSteps() { return (int) Math.signum(scroll) * (int) Math.ceil(Math.abs(scroll)); }

    public float mouseDeltaX() { return captured ? (float) deltaX : 0f; }
    public float mouseDeltaY() { return captured ? (float) deltaY : 0f; }

    public boolean isCaptured() { return captured; }
    public double cursorX() { return cursor()[0]; }
    public double cursorY() { return cursor()[1]; }

    private double[] cursor() {
        double[] x = new double[1];
        double[] y = new double[1];
        int[] windowWidth = new int[1];
        int[] windowHeight = new int[1];
        int[] imageWidth = new int[1];
        int[] imageHeight = new int[1];
        glfwGetCursorPos(window, x, y);
        glfwGetWindowSize(window, windowWidth, windowHeight);
        glfwGetFramebufferSize(window, imageWidth, imageHeight);
        double scaleX = windowWidth[0] > 0 ? imageWidth[0] / (double) windowWidth[0] : 1;
        double scaleY = windowHeight[0] > 0 ? imageHeight[0] / (double) windowHeight[0] : 1;
        return new double[] {x[0] * scaleX, y[0] * scaleY};
    }

    /** Passe en mode texte. */
    public void setTextMode(boolean enabled) {
        textMode = enabled;
        java.util.Arrays.fill(down, false);
        java.util.Arrays.fill(textKeys, false);
        typed.setLength(0);
    }

    public String typedText() { return typed.toString(); }

    public boolean textKeyPressed(int key) { return textKeys[key]; }

    public void setCaptured(boolean capture) {
        if (capture == captured) {
            return;
        }
        captured = capture;
        glfwSetInputMode(window, GLFW_CURSOR, capture ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);
        if (glfwRawMouseMotionSupported()) {
            glfwSetInputMode(window, GLFW_RAW_MOUSE_MOTION, capture ? GLFW_TRUE : GLFW_FALSE);
        }
        hasLastPos = false;
        deltaX = 0;
        deltaY = 0;
    }

    public void endFrame() {
        java.util.Arrays.fill(pressed, false);
        java.util.Arrays.fill(textKeys, false);
        typed.setLength(0);
        deltaX = 0;
        deltaY = 0;
        leftClicked = false;
        rightClicked = false;
        scroll = 0;
    }

    public void destroy() {
        glfwSetKeyCallback(window, null);
        glfwSetCharCallback(window, null);
        glfwSetCursorPosCallback(window, null);
        glfwSetMouseButtonCallback(window, null);
        glfwSetScrollCallback(window, null);
        glfwSetWindowFocusCallback(window, null);
    }
}
