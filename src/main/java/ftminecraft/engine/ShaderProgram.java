package ftminecraft.engine;

import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL11.GL_TRUE;
import static org.lwjgl.opengl.GL20.*;

/** Vertex et Fragment GLSL chargés depuis les ressources du jar. */
public final class ShaderProgram {

    private final int id;
    private final Map<String, Integer> uniforms = new HashMap<>();

    public ShaderProgram(String vertexResource, String fragmentResource) {
        int vs = compile(GL_VERTEX_SHADER, vertexResource);
        int fs = compile(GL_FRAGMENT_SHADER, fragmentResource);

        id = glCreateProgram();
        glAttachShader(id, vs);
        glAttachShader(id, fs);
        glLinkProgram(id);
        boolean linked = glGetProgrami(id, GL_LINK_STATUS) == GL_TRUE;
        String log = glGetProgramInfoLog(id);
        glDetachShader(id, vs);
        glDetachShader(id, fs);
        glDeleteShader(vs);
        glDeleteShader(fs);
        if (!linked) {
            glDeleteProgram(id);
            throw new IllegalStateException("Échec de l'édition de liens du shader (" + vertexResource + ", "
                    + fragmentResource + ") :\n" + log);
        }
    }

    private static int compile(int type, String resource) {
        String source = readResource(resource);
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) != GL_TRUE) {
            String log = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new IllegalStateException("Échec de compilation de " + resource + " :\n" + log);
        }
        return shader;
    }

    private static String readResource(String resource) {
        try (InputStream in = ShaderProgram.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Ressource introuvable : " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Lecture impossible : " + resource, e);
        }
    }

    public void bind() { glUseProgram(id); }

    private int location(String name) {
        return uniforms.computeIfAbsent(name, n -> glGetUniformLocation(id, n));
    }

    public void setMat4(String name, Matrix4fc matrix) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            glUniformMatrix4fv(location(name), false, matrix.get(stack.mallocFloat(16)));
        }
    }

    public void setVec3(String name, Vector3fc v) {
        glUniform3f(location(name), v.x(), v.y(), v.z());
    }

    public void setVec2(String name, float x, float y) {
        glUniform2f(location(name), x, y);
    }

    public void setVec3(String name, float x, float y, float z) {
        glUniform3f(location(name), x, y, z);
    }

    public void setVec4(String name, float x, float y, float z, float w) {
        glUniform4f(location(name), x, y, z, w);
    }

    public void setInt(String name, int value) {
        glUniform1i(location(name), value);
    }

    public void setFloat(String name, float value) {
        glUniform1f(location(name), value);
    }

    public void delete() { glDeleteProgram(id); }
}
