package ftminecraft.world;

/**
 * Lancer de rayon dans la grille de blocs
*/
public class Raycast {
    
    private Raycast() {}

    /** Contient le bloc touché et la face par laquelle le rayon est entré */
    public static final class Hit {
        public int x, y, z;
        public int faceX, faceY, faceZ;
    }

    /**
     * Cherche le premier bloc visable le long du rayon.
     */
    public static boolean cast(World world, double originX, double originY, double originZ,
                               double dirX, double dirY, double dirZ, double maxDistance, Hit out) {
        int x = (int) Math.floor(originX);
        int y = (int) Math.floor(originY);
        int z = (int) Math.floor(originZ);
        int stepX = dirX > 0 ? 1 : -1;
        int stepY = dirY > 0 ? 1 : -1;
        int stepZ = dirZ > 0 ? 1 : -1;

        double deltaX = dirX == 0 ? Double.MAX_VALUE : Math.abs(1 / dirX);
        double deltaY = dirY == 0 ? Double.MAX_VALUE : Math.abs(1 / dirY);
        double deltaZ = dirZ == 0 ? Double.MAX_VALUE : Math.abs(1 / dirZ);
        double nextX = dirX == 0 ? Double.MAX_VALUE : (dirX > 0 ? x + 1 - originX : originX - x) * deltaX;
        double nextY = dirY == 0 ? Double.MAX_VALUE : (dirY > 0 ? y + 1 - originY : originY - y) * deltaY;
        double nextZ = dirZ == 0 ? Double.MAX_VALUE : (dirZ > 0 ? z + 1 - originZ : originZ - z) * deltaZ;

        int faceX = 0, faceY = 0, faceZ = 0;
        double travelled = 0;
        while (travelled <= maxDistance) {
            int id = world.blockId(x, y, z);
            if (id != Block.AIR.ordinal() && id != Block.WATER.ordinal()) {
                out.x = x;
                out.y = y;
                out.z = z;
                out.faceX = faceX;
                out.faceY = faceY;
                out.faceZ = faceZ;
                return true;
            }
            // On franchit la frontière la plus proche ; la face d'entrée de la case suivante lui fait face.
            if (nextX <= nextY && nextX <= nextZ) {
                travelled = nextX;
                nextX += deltaX;
                x += stepX;
                faceX = -stepX;
                faceY = 0;
                faceZ = 0;
            } else if (nextY <= nextZ) {
                travelled = nextY;
                nextY += deltaY;
                y += stepY;
                faceX = 0;
                faceY = -stepY;
                faceZ = 0;
            } else {
                travelled = nextZ;
                nextZ += deltaZ;
                z += stepZ;
                faceX = 0;
                faceY = 0;
                faceZ = -stepZ;
            }
        }
        return false;
    }
}
