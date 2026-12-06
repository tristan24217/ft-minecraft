package ftminecraft.client.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.Random;
import java.util.function.Supplier;

import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import ftminecraft.world.gen.Biome;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.stb.STBVorbis.*;

/**
 * Gestion de la musique dans le monde : de temps en temps un morceau, puis plusieurs minutes de silence.
 */
public final class MusicPlayer {
    
    /** Les endroits qui ont leur musique. */
    public enum Place {
        PLAINS, FOREST, DESERT, SWAMP, COLD, OCEAN, CAVE;

        public static Place of(Biome biome) {
            return switch (biome) {
                case PLAINS -> PLAINS;
                case FOREST -> FOREST;
                case DESERT, CANYON -> DESERT;
                case SWAMP -> SWAMP;
                case TUNDRA, MOUNTAINS -> COLD;
                case OCEAN -> OCEAN;
            };
        }
    }

    /** Où l'on est quand un morceau commence. */
    public record Situation(Place place, boolean night) {}

    // Les morceaux de VoxeLibre.
    private static final String FARMER = "exhale_and_tim_unwin-farmer";
    private static final String WILDERNESS = "Herowl-Home_in_the_Wilderness";
    private static final String CUBE_WALTZ = "DarkReaven-cube_waltz";
    private static final String BUILD_NEXT = "DarkReaven-what_we_will_build_next";
    private static final String MAGIC_FOREST = "DarkReaven-magic_of_the_forest";
    private static final String HAILING_FOREST = "Jester-Hailing_Forest";
    private static final String KURU = "DarkReaven-kuru";
    private static final String GENNA = "DarkReaven-genna";
    private static final String VALLEY_OF_GHOSTS = "exhale_and_tim_unwin-valley_of_ghosts";
    private static final String PIANO_CUBICO = "DarkReaven-slow_piano_cubico";
    private static final String STARRY_SKY = "DarkReaven-starry_sky_at_winter";
    private static final String NOSTALGIC = "DarkReaven-nostalgic_block";
    private static final String LULLABY = "diminixed-pianowtune02";
    private static final String CALMED_CUBE = "DarkReaven-calmed_cube";
    private static final String DEEP_MINING = "DarkReaven-deep_mining";
    private static final String WATCHFUL = "DarkReaven-watchful";
    private static final String NIGHTFALL = "DarkReaven-beat_at_nightfall";

    private static final String[][] TRACKS = new String[Place.values().length][];
    static {
        TRACKS[Place.PLAINS.ordinal()] = new String[] {FARMER, WILDERNESS, CUBE_WALTZ, BUILD_NEXT};
        TRACKS[Place.FOREST.ordinal()] = new String[] {MAGIC_FOREST, HAILING_FOREST, CUBE_WALTZ};
        TRACKS[Place.DESERT.ordinal()] = new String[] {KURU, GENNA};
        TRACKS[Place.SWAMP.ordinal()] = new String[] {VALLEY_OF_GHOSTS, PIANO_CUBICO};
        TRACKS[Place.COLD.ordinal()] = new String[] {STARRY_SKY, NOSTALGIC};
        TRACKS[Place.OCEAN.ordinal()] = new String[] {CALMED_CUBE, LULLABY};
        TRACKS[Place.CAVE.ordinal()] = new String[] {DEEP_MINING, WATCHFUL};
    }
    private static final String[] NIGHT_TRACKS = {NIGHTFALL, PIANO_CUBICO, STARRY_SKY};

    private static final double FIRST_DELAY_MIN = 20;  // secondes avant le premier morceau
    private static final double FIRST_DELAY_MAX = 60;
    private static final double DELAY_MIN = 120;
    private static final double DELAY_MAX = 300;
    private static final double RESUME_DELAY = 3;
    private static final double FADE_IN = 3;
    private static final double FADE_OUT = 2;
    private static final float DEFAULT_VOLUME = 0.3f;
    private static final int BUFFERS = 4;

    private final Supplier<Situation> situation;
    private final Random random = new Random();

    private int source;
    private final int[] buffers = new int[BUFFERS];

    private long decoder;
    private ByteBuffer ogg;
    private ShortBuffer pcm;
    private int channels;
    private int rate;
    private int format;
    private String current;
    private String previous; // pour ne pas rejouer deux fois de suite le même

    private boolean on = true;
    private float volume = DEFAULT_VOLUME;
    private double wait;
    private double fade;
    private boolean fadingOut;
    private boolean skipping;

    public MusicPlayer(SoundSystem sound, Supplier<Situation> situation) {
        this.situation = situation;
        wait = between(FIRST_DELAY_MIN, FIRST_DELAY_MAX);
        if (sound.isEnabled()) {
            source = alGenSources();
            alSourcei(source, AL_SOURCE_RELATIVE, AL_TRUE); // la musique ne vient de nulle part
            alSource3f(source, AL_POSITION, 0, 0, 0);
            for (int i = 0; i < BUFFERS; i++) {
                buffers[i] = alGenBuffers();
            }
        }
    }

    /** A chaque image. */
    public void update(double dt) {
        if (source == 0) {
            return;
        }
        if (decoder == 0) {
            if (on) {
                wait -= dt;
                if (wait <= 0) {
                    start(pick(situation.get()));
                }
            }
            return;
        }
        if (fadingOut) {
            fade -= dt / FADE_OUT;
            if (fade <= 0) {
                stop();
                return;
            }
        } else {
            fade = Math.min(1, fade + dt / FADE_IN);
        }
        alSourcef(source, AL_GAIN, (float) (volume * fade));
        stream();
    }

    public boolean isOn() {
        return on;
    }

    /** Coupe la musique, ou la remet. */
    public void setOn(boolean on) {
        this.on = on;
        if (!on && decoder != 0) {
            fadingOut = true;
            skipping = false;
        } else if (on && decoder != 0) {
            fadingOut = false;
        } else if (on) {
            wait = RESUME_DELAY;
        }
    }

    /** Passe au morceau suivant. */
    public void next() {
        on = true;
        if (decoder != 0) {
            fadingOut = true;
            skipping = true;
        } else {
            wait = 0;
        }
    }

    /** Volume de la musique, de 0 à 1. */
    public void setVolume(float volume) {
        this.volume = Math.max(0, Math.min(1, volume));
    }

    public float volume() {
        return volume;
    }

    /** Le morceau en cours. */
    public String current() {
        return current;
    }

    public void shutdown() {
        if (source == 0) {
            return;
        }
        stop();
        alDeleteSources(source);
        alDeleteBuffers(buffers);
        source = 0;
    }

    /** Un morceau pour cet endroit et pas le même que le dernier. */
    private String pick(Situation where) {
        String[] tracks = where.night() && where.place() != Place.CAVE && random.nextBoolean()
                ? NIGHT_TRACKS : TRACKS[where.place().ordinal()];
        String track;
        do {
            track = tracks[random.nextInt(tracks.length)];
        } while (track.equals(previous) && tracks.length > 1);
        return track;
    }

    private void start(String track) {
        ogg = read("/music/" + track + ".ogg");
        if (ogg == null) {
            wait = between(DELAY_MIN, DELAY_MAX);
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer error = stack.mallocInt(1);
            decoder = stb_vorbis_open_memory(ogg, error, null);
            if (decoder == 0) {
                System.err.println("[musique] OGG illisible : " + track + " (erreur " + error.get(0) + ")");
                MemoryUtil.memFree(ogg);
                ogg = null;
                wait = between(DELAY_MIN, DELAY_MAX);
                return;
            }
            STBVorbisInfo info = STBVorbisInfo.malloc(stack);
            stb_vorbis_get_info(decoder, info);
            channels = info.channels();
            rate = info.sample_rate();
        }
        format = channels == 1 ? AL_FORMAT_MONO16 : AL_FORMAT_STEREO16;
        pcm = MemoryUtil.memAllocShort(rate * channels);
        current = track;
        previous = track;
        fade = 0;
        fadingOut = false;
        skipping = false;
        alSourcef(source, AL_GAIN, 0);
        for (int buffer : buffers) {
            if (fill(buffer)) {
                alSourceQueueBuffers(source, buffer);
            }
        }
        alSourcePlay(source);
        System.out.println("[musique] " + track);
    }

    /** Remplace les tranches déjà jouées par les suivantes. */
    private void stream() {
        int played = alGetSourcei(source, AL_BUFFERS_PROCESSED);
        for (int i = 0; i < played; i++) {
            int buffer = alSourceUnqueueBuffers(source);
            if (fill(buffer)) {
                alSourceQueueBuffers(source, buffer);
            }
        }
        if (alGetSourcei(source, AL_BUFFERS_QUEUED) == 0) {
            stop();
        } else if (alGetSourcei(source, AL_SOURCE_STATE) != AL_PLAYING) {
            alSourcePlay(source);
        }
    }

    /** Décode la tranche suivante dans ce buffer. */
    private boolean fill(int buffer) {
        pcm.clear();
        int frames = stb_vorbis_get_samples_short_interleaved(decoder, channels, pcm);
        if (frames <= 0) {
            return false;
        }
        pcm.limit(frames * channels);
        alBufferData(buffer, format, pcm, rate);
        return true;
    }

    /** Arrête le morceau, libère sa mémoire, et compte le silence jusqu'au prochain. */
    private void stop() {
        if (decoder == 0) {
            return;
        }
        alSourceStop(source);
        alSourcei(source, AL_BUFFER, 0);
        stb_vorbis_close(decoder);
        decoder = 0;
        MemoryUtil.memFree(ogg);
        MemoryUtil.memFree(pcm);
        ogg = null;
        pcm = null;
        current = null;
        wait = skipping ? 0 : between(DELAY_MIN, DELAY_MAX);
        skipping = false;
        fadingOut = false;
    }

    private double between(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    /** Le fichier entier en mémoire native. */
    private static ByteBuffer read(String path) {
        try (InputStream in = MusicPlayer.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("[musique] Morceau introuvable : " + path);
                return null;
            }
            byte[] bytes = in.readAllBytes();
            return MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
        } catch (IOException e) {
            System.err.println("[musique] Lecture impossible : " + path + " (" + e.getMessage() + ")");
            return null;
        }
    }
}
