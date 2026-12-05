package ftminecraft.client;

import ftminecraft.client.render.ItemRenderer;
import ftminecraft.client.render.PlayerRenderer;
import ftminecraft.world.Block;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Notre propre bras, vu à la première personne en bas à droite de l'écran, ou le bloc qu'on tient.
 */
public final class FirstPersonHand {

    private static final float FOV = (float) Math.toRadians(70);
    private static final double SWING_TIME = 0.3;
    private static final double STRIDE = 0.9;

    // Le bras du joueur.
    private static final Vector3f SHOULDER = new Vector3f(0.58f, -0.62f, 0.12f);
    private static final Vector3f HAND = new Vector3f(0.34f, -0.20f, -0.56f);
    private static final float ARM_WIDTH = 0.2f;
    // Le bloc tenu.
    private static final Vector3f HELD = new Vector3f(0.46f, -0.34f, -0.72f);
    private static final float HELD_SIZE = 0.2f;

    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f model = new Matrix4f();
    private final Matrix4f transform = new Matrix4f();
    private final Vector3f direction = new Vector3f();
    private double swingTime;
    private double walked;
    private double bobAmount;

    /** Un coup de bras. */
    public void swing() {
        swingTime = SWING_TIME;
    }

    public void update(double dt, double horizontalSpeed, boolean onGround) {
        swingTime = Math.max(0, swingTime - dt);
        walked += horizontalSpeed * dt;
        double wanted = onGround ? Math.min(1, horizontalSpeed / 4.3) : 0;
        bobAmount += (wanted - bobAmount) * Math.min(1, dt * 8);
    }

    /**
     * Dessine le bras, ou le bloc tenu s'il y en a un.
     */
    public void render(PlayerRenderer players, ItemRenderer items, Block held, float aspect,
                       Vector3fc lightDirection, Vector3fc lightColor, Vector3fc ambient, float brightness) {
        projection.setPerspective(FOV, aspect, 0.05f, 10f);

        // Coup : un geste rapide vers le bas et vers le centre, puis retour.
        float progress = swingTime <= 0 ? 0 : (float) (1 - swingTime / SWING_TIME);
        float strike = (float) Math.sin(Math.sqrt(progress) * Math.PI);
        // Marche : la main décrit un petit arc, gauche-droite et haut-bas.
        float phase = (float) (walked / STRIDE * Math.PI);
        float bobX = (float) (Math.sin(phase) * 0.025 * bobAmount);
        float bobY = (float) (-Math.abs(Math.cos(phase)) * 0.035 * bobAmount);

        model.translation(bobX, bobY, 0)
                .rotateY(0.35f * strike)
                .rotateX(-0.6f * strike);
        if (held != null) {
            float size = held.plant ? HELD_SIZE * 1.3f : HELD_SIZE;
            model.translate(HELD).rotateX((float) Math.toRadians(20)).rotateY((float) Math.toRadians(-45)).scale(size);
            projection.mul(model, transform);
            items.renderHeld(transform, held, brightness);
        } else {
            HAND.sub(SHOULDER, direction);
            float length = direction.length();
            model.translate(SHOULDER)
                    .rotateTowards(direction.x, direction.y, direction.z, 0, 1, 0)
                    .translate(-ARM_WIDTH / 2, -ARM_WIDTH / 2, 0)
                    .scale(ARM_WIDTH, ARM_WIDTH, length);
            players.renderArm(projection, model, lightDirection, lightColor, ambient);
        }
    }
}
