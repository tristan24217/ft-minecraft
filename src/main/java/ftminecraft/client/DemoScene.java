package ftminecraft.client;

import ftminecraft.engine.Mesh;
import ftminecraft.engine.MeshBuilder;

/**
 * Scène de test provisoire.
 */
final class DemoScene {

    static final int SIZE = 192;

    private DemoScene() {}

    static int height(int x, int z) {
        if (x < 0 || z < 0 || x >= SIZE || z >= SIZE) {
            return 0;
        }
        double h = 8
                + 4.0 * Math.sin(x * 0.11) * Math.cos(z * 0.09)
                + 3.0 * Math.sin((x + z) * 0.05)
                + 1.5 * Math.cos(x * 0.31 - z * 0.23);
        return Math.max(1, (int) Math.floor(h));
    }

    static Mesh build() {
        MeshBuilder mb = new MeshBuilder();
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int h = height(x, z);

                // Légère variation de teinte par bloc pour que le relief et le mouvement soient lisibles.
                float tint = 0.92f + 0.08f * (((x * 73856093) ^ (z * 19349663)) & 15) / 15f;
                float gr = 0.36f * tint, gg = 0.62f * tint, gb = 0.24f * tint; // herbe
                float dr = 0.47f * tint, dg = 0.34f * tint, db = 0.22f * tint; // terre

                mb.quad(x, h, z + 1, x + 1, h, z + 1, x + 1, h, z, x, h, z, 0, 1, 0, gr, gg, gb);

                int n = height(x + 1, z);
                if (n < h) {
                    mb.quad(x + 1, n, z + 1, x + 1, n, z, x + 1, h, z, x + 1, h, z + 1, 1, 0, 0, dr, dg, db);
                }
                n = height(x - 1, z);
                if (n < h) {
                    mb.quad(x, n, z, x, n, z + 1, x, h, z + 1, x, h, z, -1, 0, 0, dr, dg, db);
                }
                n = height(x, z + 1);
                if (n < h) {
                    mb.quad(x, n, z + 1, x + 1, n, z + 1, x + 1, h, z + 1, x, h, z + 1, 0, 0, 1, dr, dg, db);
                }
                n = height(x, z - 1);
                if (n < h) {
                    mb.quad(x + 1, n, z, x, n, z, x, h, z, x + 1, h, z, 0, 0, -1, dr, dg, db);
                }
            }
        }
        return mb.build();
    }
}
