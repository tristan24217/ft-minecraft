package ftminecraft.client.audio;

import ftminecraft.entity.Player;
import ftminecraft.world.Block;
import ftminecraft.world.World;

/**
 * Les bruits de nos propres mouvements.
 */
public final class PlayerSounds {

    private static final double STEP_LENGTH = 1.7;   // blocs parcourus entre deux pas
    private static final double STROKE_LENGTH = 2.5;
    private static final double LANDING_SPEED = -6;
    private static final double SPLASH_SPEED = -4;

    private final SoundSystem sound;
    private double walked;
    private boolean wasOnGround = true;
    private boolean wasSwimming;
    private SoundMaterial lastGround;

    public PlayerSounds(SoundSystem sound) {
        this.sound = sound;
    }

    public void update(World world, Player player, double previousVelocityY, double dt) {
        double moved = Math.hypot(player.velocity.x, player.velocity.z) * dt;
        boolean onGround = player.isOnGround() && !player.isFlying();
        boolean swimming = player.isSwimming();

        if (swimming && !wasSwimming && previousVelocityY < SPLASH_SPEED) {
            sound.playLocal(SoundMaterial.WATER.step, 1.0f); // plongeon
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
            if (walked > STROKE_LENGTH) {
                walked = 0;
                sound.playLocal(SoundMaterial.WATER.step, SoundMaterial.WATER.stepGain * 2);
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
        if (ground != null) {
            sound.playLocal(ground.step, Math.min(1, ground.stepGain * 2 * loudness));
        }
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
