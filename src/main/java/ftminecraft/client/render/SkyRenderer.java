package ftminecraft.client.render;

import ftminecraft.client.Camera;
import ftminecraft.client.DayCycle;
import ftminecraft.engine.ShaderProgram;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

import org.joml.Matrix4f;

/**
 * Dégradé du zénith à l'horizon, soleil, lune et étoiles
 */
public final class SkyRenderer {
    
    private final ShaderProgram shader = new ShaderProgram("/shaders/sky.vert", "/shaders/sky.frag");
    private final int vao = glGenVertexArrays();
    private final Matrix4f inverse = new Matrix4f();

    public void render(Camera camera, float aspect, DayCycle day) {
        camera.viewProjection(aspect).invert(inverse);
        shader.bind();
        shader.setMat4("uInverseViewProjection", inverse);
        shader.setVec3("uZenith", day.zenithColor());
        shader.setVec3("uHorizon", day.horizonColor());
        shader.setVec3("uSunDirection", day.sunDirection());
        shader.setFloat("uDaylight", day.daylight());
        shader.setFloat("uSunset", day.sunset());

        glDisable(GL_DEPTH_TEST);
        glDepthMask(false);
        glBindVertexArray(vao);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glDepthMask(true);
        glEnable(GL_DEPTH_TEST);
    }

    public void delete() {
        glDeleteVertexArrays(vao);
        shader.delete();
    }
}
