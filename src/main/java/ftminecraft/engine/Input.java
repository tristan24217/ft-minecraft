package ftminecraft.engine;

import static org.lwjgl.glfw.GLFW.*;

public final class Input {

    private final long window;
    private final boolean[] down = new boolean[GLFW_KEY_LAST + 1];
    private final boolean[] pressed = new boolean[GLFW_KEY_LAST + 1];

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
            if (action == GLFW_PRESS) {
                down[key] = true;
                pressed[key] = true;
            } else if (action == GLFW_RELEASE) {
                down[key] = false;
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
        deltaX = 0;
        deltaY = 0;
        leftClicked = false;
        rightClicked = false;
        scroll = 0;
    }

    public void destroy() {
        glfwSetKeyCallback(window, null);
        glfwSetCursorPosCallback(window, null);
        glfwSetMouseButtonCallback(window, null);
        glfwSetScrollCallback(window, null);
        glfwSetWindowFocusCallback(window, null);
    }
}
