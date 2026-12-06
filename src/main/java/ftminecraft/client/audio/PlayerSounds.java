package ftminecraft.client.audio;

import ftminecraft.entity.Player;
import ftminecraft.world.Block;
import ftminecraft.world.World;

/**
 * Les bruits de nos propres mouvements.
 */
public final class PlayerSounds {

    private static final double STEP_LENGTH = 1.7;   // blocs parcourus entre deux pas
    private static final double STROKE_LENGTH = 3.0;
    private static final double LANDING_SPEED = -6;
    private static final double SPLASH_SPEED = -4;
    private static final double WATER_GAP = 1.8;

    private final SoundSystem sound;
    private double walked;
    private boolean wasOnGround = true;
    private boolean wasSwimming;
    private SoundMaterial lastGround;
    private double waterQuiet;

    public PlayerSounds(SoundSystem sound) {
        this.sound = sound;
    }

    public void update(World world, Player player, double previousVelocityY, double dt) {
        double moved = Math.hypot(player.velocity.x, player.velocity.z) * dt;
        boolean onGround = player.isOnGround() && !player.isFlying();
        boolean swimming = player.isSwimming();
        waterQuiet = Math.max(0, waterQuiet - dt);

        if (swimming && !wasSwimming && previousVelocityY < SPLASH_SPEED) {
            splash(1.0f, true); // plongeon
        }
        if (onGround) {
            lastGround = groundUnder(world, player);
        }
        if (onGround && !wasOnGround && previousVelocityY < LANDING_SPEED) {
            step(lastGround, 2.0f); // atterrissage
        } else if (!onGround && wasOnGround && player.velocity.y > 0 && !swimming) {
            step(lastGround, 1.0f); // saut
        }

        if (swimming) {
            walked += moved;
            if (walked > STROKE_LENGTH && splash(SoundMaterial.WATER.stepGain * 2, false)) {
                walked = 0;
            }
        } else if (onGround) {
            walked += moved;
            if (walked > STEP_LENGTH) {
                walked = 0;
                step(lastGround, 1.0f);
            }
        }
        wasOnGround = onGround;
        wasSwimming = swimming;
    }

    /** Un pas sur ce sol. */
    private void step(SoundMaterial ground, float loudness) {
        if (ground == SoundMaterial.WATER) {
            splash(Math.min(1, ground.stepGain * 1.5f * loudness), false); // on patauge
        } else if (ground != null) {
            sound.playLocal(ground.step, Math.min(1, ground.stepGain * 2 * loudness));
        }
    }

    /** Bruit d'un clapotis. */
    private boolean splash(float gain, boolean force) {
        if (waterQuiet > 0 && !force) {
            return false;
        }
        sound.playLocal(SoundMaterial.WATER.step, gain);
        waterQuiet = WATER_GAP;
        return true;
    }

    /** La famille du bloc sous nos pieds, ou l'eau si on y marche. */
    private static SoundMaterial groundUnder(World world, Player player) {
        int x = (int) Math.floor(player.position.x);
        int y = (int) Math.floor(player.position.y - 0.05);
        int z = (int) Math.floor(player.position.z);
        if (world.blockId(x, y + 1, z) == Block.WATER.ordinal()) {
            return SoundMaterial.WATER;
        }
        return SoundMaterial.of(Block.byId(world.blockId(x, y, z)));
    }
}
