package ftminecraft.client;

import java.util.ArrayList;
import java.util.List;

import ftminecraft.client.render.TextRenderer;
import ftminecraft.engine.Input;

import static org.lwjgl.glfw.GLFW.*;

public final class Chat {
    
    private static final int MAX_INPUT = 100;
    private static final int HISTORY = 100;
    private static final int VISIBLE_LINES = 10;
    private static final double SHOW_SECONDS = 10; // Temps d'affichage d'une ligne
    private static final double FADE_SECONDS = 1;
    private static final int WIDTH = 320;
    private static final int BOTTOM = 48;
    private static final int PLAYER_COLOR = 0xFFFFFFFF;
    private static final int ANNOUNCE_COLOR = 0xFFFFFF55;
    private static final int BACKGROUND = 0x80000000;

    private record Line(String text, int color, double time) {}

    private final List<Line> lines = new ArrayList<>();
    private final StringBuilder draft = new StringBuilder();
    private boolean open;
    private boolean recapture;

    /** Ajout d'une ligne reçue du serveur. */
    public void add(String from, String text, double now) {
        boolean announce = from.isEmpty();
        lines.add(new Line(announce ? text : "<" + from + "> " + text, announce ? ANNOUNCE_COLOR : PLAYER_COLOR, now));
        if (lines.size() > HISTORY) {
            lines.remove(0);
        }
    }

    public boolean isOpen() {
        return open;
    }

    public void open(Input input) {
        open = true;
        draft.setLength(0);
        recapture = input.isCaptured();
        input.setCaptured(false);
        input.setTextMode(true);
    }

    public void close(Input input) {
        if (!open) {
            return;
        }
        open = false;
        input.setTextMode(false);
        if (recapture) {
            input.setCaptured(true);
        }
    }

    /** Lit le clavier pendant la saisie. */
    public String update(Input input) {
        if (!open) {
            return null;
        }
        input.typedText().codePoints().filter(c -> !Character.isISOControl(c)).forEach(c -> {
            if (draft.codePointCount(0, draft.length()) < MAX_INPUT) {
                draft.appendCodePoint(c);
            }
        });
        if (input.textKeyPressed(GLFW_KEY_BACKSPACE) && draft.length() > 0) {
            draft.setLength(draft.offsetByCodePoints(draft.length(), -1));
        }
        if (input.textKeyPressed(GLFW_KEY_ESCAPE)) {
            close(input);
            return null;
        }
        if (input.textKeyPressed(GLFW_KEY_ENTER) || input.textKeyPressed(GLFW_KEY_KP_ENTER)) {
            String text = draft.toString().trim();
            close(input);
            return text.isEmpty() ? null : text;
        }
        return null;
    }

    public void draw(TextRenderer text, int width, int height, double now) {
        int s = TextRenderer.autoScale(width, height);
        text.begin(width, height, s);
        int lineHeight = text.lineHeight();
        int left = 2 * s;
        int chatWidth = Math.min(WIDTH * s, width - 4 * s);

        if (open) {
            // La ligne de saisie, tout en bas, avec un curseur qui clignote.
            int top = height - lineHeight - 3 * s;
            text.rect(left, top - s, width - 4 * s, lineHeight + 2 * s, BACKGROUND);
            String shown = draft + ((long) (now * 2) % 2 == 0 ? "_" : "");
            while (text.width(shown) > width - 8 * s && shown.length() > 1) {
                shown = shown.substring(1); // trop long : on montre la fin
            }
            text.text(shown, left + s, top, PLAYER_COLOR, true);
        }

        // Les messages, du plus récent (en bas) au plus ancien.
        float bottom = height - BOTTOM * s;
        int drawn = 0;
        for (int i = lines.size() - 1; i >= 0 && drawn < VISIBLE_LINES; i--) {
            Line line = lines.get(i);
            float alpha = 1;
            if (!open) {
                alpha = (float) Math.min(1, (SHOW_SECONDS + FADE_SECONDS - (now - line.time)) / FADE_SECONDS);
                if (alpha <= 0) {
                    break; // les suivantes sont encore plus vieilles
                }
            }
            List<String> wrapped = text.wrap(line.text, chatWidth - 2 * s);
            for (int j = wrapped.size() - 1; j >= 0 && drawn < VISIBLE_LINES; j--) {
                float top = bottom - (drawn + 1) * lineHeight;
                text.rect(left, top, chatWidth, lineHeight, fade(BACKGROUND, alpha));
                text.text(wrapped.get(j), left + s, top, fade(line.color, alpha), true);
                drawn++;
            }
        }
        text.end();
    }

    /** Même couleur avec opacité selon alpha. */
    private static int fade(int argb, float alpha) {
        int a = Math.round((argb >>> 24) * alpha);
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
