package ftminecraft.client.render;

import org.joml.Matrix4fc;

/**
 * Volume de vision de la caméra, sous forme de 6 plans extraits de la matrice projection * vue
 */
public final class Frustum {

    private final float[] planes = new float[24];

    public void set(Matrix4fc m) {
        float r0x = m.m00(), r0y = m.m10(), r0z = m.m20(), r0w = m.m30();
        float r1x = m.m01(), r1y = m.m11(), r1z = m.m21(), r1w = m.m31();
        float r2x = m.m02(), r2y = m.m12(), r2z = m.m22(), r2w = m.m32();
        float r3x = m.m03(), r3y = m.m13(), r3z = m.m23(), r3w = m.m33();

        plane(0, r3x + r0x, r3y + r0y, r3z + r0z, r3w + r0w);
        plane(1, r3x - r0x, r3y - r0y, r3z - r0z, r3w - r0w);
        plane(2, r3x + r1x, r3y + r1y, r3z + r1z, r3w + r1w);
        plane(3, r3x - r1x, r3y - r1y, r3z - r1z, r3w - r1w);
        plane(4, r3x + r2x, r3y + r2y, r3z + r2z, r3w + r2w);
        plane(5, r3x - r2x, r3y - r2y, r3z - r2z, r3w - r2w);
    }

    private void plane(int index, float a, float b, float c, float d) {
        planes[index * 4] = a;
        planes[index * 4 + 1] = b;
        planes[index * 4 + 2] = c;
        planes[index * 4 + 3] = d;
    }

    /**
     * Vrai si la boîte alignée sur les axes touche le volume de vision.
     */
    public boolean intersectsBox(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        for (int i = 0; i < 24; i += 4) {
            float a = planes[i];
            float b = planes[i + 1];
            float c = planes[i + 2];
            float x = a > 0 ? maxX : minX;
            float y = b > 0 ? maxY : minY;
            float z = c > 0 ? maxZ : minZ;
            if (a * x + b * y + c * z + planes[i + 3] < 0) {
                return false;
            }
        }
        return true;
    }
}
