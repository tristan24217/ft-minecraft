package ftminecraft.client.audio;

import java.util.Collection;
import java.util.Random;

import ftminecraft.client.RemotePlayer;
import ftminecraft.world.Block;
import ftminecraft.world.World;

/**
 * Le bruit des autres (joueurs et monstres).
 */
public class EntitySounds {
    
    private static final double STEP_LENGTH = 1.7;
    private static final double GROWL_MIN = 6;
    private static final double GROWL_MAX = 16;
    private static final double MOUTH = 1.6; // Hauteur de la tête

    private static final float GROWL_GAIN = 0.5f;
    private static final float ZOMBIE_HURT_GAIN = 0.8f;
    private static final float ZOMBIE_DEATH_GAIN = 0.9f;
    private static final float SIZZLE_GAIN = 0.3f;
    private static final float PUNCH_GAIN = 0.8f;
    private static final float SWIM_GAIN = 0.4f;
    private static final double SPLASH_GAP = 1.8;
    private static final double CHEST = 1.0;

    private final SoundSystem sound;
    private final Random random = new Random();

    public EntitySounds(SoundSystem sound) {
        this.sound = sound;
    }

    public void update(World world, Collection<RemotePlayer> players, Collection<RemotePlayer> mobs, double dt) {
        for (RemotePlayer other : players) {
            footsteps(world, other, dt);
        }
        for (RemotePlayer mob : mobs) {
            footsteps(world, mob, dt);
            growl(mob, dt);
        }
    }

    /** Quelqu'un a été frappé. */
    public void hurt(RemotePlayer who, boolean mob, boolean punched) {
        if (punched) {
            play("default_punch", who, CHEST, PUNCH_GAIN);
        }
        if (mob) {
            play("mobs_mc_zombie_hurt", who, MOUTH, ZOMBIE_HURT_GAIN);
            if (who.burning) {
                play("fire_extinguish_flame", who, 1.0, SIZZLE_GAIN);
            }
        } else {
            play("player_damage", who, MOUTH, 1.0f);
        }
    }

    /** Quelqu'un meurt. */
    public void died(RemotePlayer who, boolean mob) {
        if (who.isDying()) {
            return;
        }
        if (mob) {
            play("mobs_mc_zombie_death", who, MOUTH, ZOMBIE_DEATH_GAIN);
        } else {
            play("player_damage", who, MOUTH, 1.0f);
        }
    }

    /** Un autre joueur change un bloc */
    public void blockChanged(Block old, Block now, int x, int y, int z) {
        boolean broken = now == Block.AIR || (now == Block.WATER && old == Block.ICE); // la glace fond en eau
        SoundMaterial material = SoundMaterial.of(broken ? old : now);
        if (material == null) {
            return;
        }
        String name = broken ? material.dug : material.place;
        float gain = broken ? material.dugGain : material.placeGain;
        if (name != null) {
            sound.play(name, x + 0.5, y + 0.5, z + 0.5, gain);
        }
    }

    /** Bruit de pas tous les STEP_LENGTH blocs. */
    private void footsteps(World world, RemotePlayer who, double dt) {
        who.splashQuiet = Math.max(0, who.splashQuiet - dt);
        if (who.isDying() || who.walked() - who.stepMark < STEP_LENGTH) {
            return;
        }
        who.stepMark = who.walked();
        int x = (int) Math.floor(who.position.x);
        int z = (int) Math.floor(who.position.z);
        int feet = (int) Math.floor(who.position.y + 0.05);
        if (world.blockId(x, feet, z) == Block.WATER.ordinal()) {
            if (who.splashQuiet == 0) {
                play(SoundMaterial.WATER.step, who, 0, SWIM_GAIN);
                who.splashQuiet = SPLASH_GAP;
            }
            return;
        }
        Block ground = Block.byId(world.blockId(x, (int) Math.floor(who.position.y - 0.05), z));
        SoundMaterial material = ground.isSolid() ? SoundMaterial.of(ground) : null;
        if (material != null) {
            play(material.step, who, 0, Math.min(1, material.stepGain * 2));
        }
    }

    /** Grogne d'un zombie de temps en temps. */
    private void growl(RemotePlayer mob, double dt) {
        if (mob.isDying()) {
            return;
        }
        if (mob.growlTimer == 0) {
            mob.growlTimer = nextGrowl();
            return;
        }
        mob.growlTimer -= dt;
        if (mob.growlTimer <= 0) {
            play("mobs_mc_zombie_growl", mob, MOUTH, GROWL_GAIN);
            mob.growlTimer = nextGrowl();
        }
    }

    private double nextGrowl() {
        return GROWL_MIN + random.nextDouble() * (GROWL_MAX - GROWL_MIN);
    }

    private void play(String name, RemotePlayer who, double height, float gain) {
        sound.play(name, who.position.x, who.position.y, who.position.z, gain);
    }
}
