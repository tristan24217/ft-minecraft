package ftminecraft.client.render;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL30.*;

import java.nio.ByteBuffer;
import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import ftminecraft.engine.ShaderProgram;

/**
 * Occlusion ambiante en espace écran (SSAO).
 */
public final class AmbientOcclusion {
    
    private static final int KERNEL_SIZE = 16;
    private static final float RADIUS = 1.0f;
    private static final float STRENGTH = 0.85f;

    private final ShaderProgram ssaoShader = new ShaderProgram("/shaders/fullscreen.vert", "/shaders/ssao.frag");
    private final ShaderProgram blurShader = new ShaderProgram("/shaders/fullscreen.vert", "/shaders/ssao_apply.frag");
    private final int vao = glGenVertexArrays();
    private final int framebuffer = glGenFramebuffers();
    private int aoTexture;
    private int width;
    private int height;
    private final Matrix4f inverseProjection = new Matrix4f();

    public AmbientOcclusion() {
        // Points d'échantillonnage dans la demi-sphère.
        Random random = new Random(1234);
        ssaoShader.bind();
        for (int i = 0; i < KERNEL_SIZE; i++) {
            Vector3f sample = new Vector3f(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1,
                    0.2f + 0.8f * random.nextFloat()).normalize().mul(0.2f + 0.8f * random.nextFloat());
            float scale = (float) i / KERNEL_SIZE;
            sample.mul(0.1f + 0.9f * scale * scale);
            ssaoShader.setVec3("uKernel[" + i + "]", sample);
        }
        ssaoShader.setFloat("uRadius", RADIUS);
        ssaoShader.setInt("uDepth", 0);
        blurShader.bind();
        blurShader.setFloat("uStrength", STRENGTH);
        blurShader.setInt("uOcclusion", 0);
    }

    public void apply(SceneTarget scene, Matrix4f projection) {
        ensureSize(scene.width(), scene.height());
        projection.invert(inverseProjection);

        glDisable(GL_DEPTH_TEST);
        glDepthMask(false);
        glBindVertexArray(vao);

        // Calcul de l'occlusion dans aoTexture.
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glViewport(0, 0, width, height);
        ssaoShader.bind();
        ssaoShader.setMat4("uProjection", projection);
        ssaoShader.setMat4("uInverseProjection", inverseProjection);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, scene.depthTexture());
        glDrawArrays(GL_TRIANGLES, 0, 3);

        // Flou et application
        scene.bind();
        blurShader.bind();
        glBindTexture(GL_TEXTURE_2D, aoTexture);
        glEnable(GL_BLEND);
        glBlendFunc(GL_DST_COLOR, GL_ZERO);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glDisable(GL_BLEND);

        glDepthMask(true);
        glEnable(GL_DEPTH_TEST);
    }

    private void ensureSize(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height) {
            return;
        }
        width = newWidth;
        height = newHeight;
        if (aoTexture != 0) {
            glDeleteTextures(aoTexture);
        }
        aoTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, aoTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, width, height, 0, GL_RED, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D, 0);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, aoTexture, 0);
        int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        if (status != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Framebuffer de l'occlusion incomplet : 0x" + Integer.toHexString(status));
        }
    }

    public void delete() {
        glDeleteFramebuffers(framebuffer);
        if (aoTexture != 0) {
            glDeleteTextures(aoTexture);
        }
        glDeleteVertexArrays(vao);
        ssaoShader.delete();
        blurShader.delete();
    }
}
