package ftminecraft.client.audio;

import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_LINEAR_DISTANCE_CLAMPED;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.stb.STBVorbis.stb_vorbis_decode_memory;
import static org.lwjgl.system.libc.LibCStdlib.free;
import static org.lwjgl.openal.AL11.alSource3i;
import static org.lwjgl.openal.EXTEfx.*;

/**
 * Les sons du jeu, joués par OpenAL.
 */
public final class SoundSystem {
    
    private static final int VOICES = 32;
    private static final float REFERENCE_DISTANCE = 2; // Volume à 100% jusqu'à 2 blocs de distance
    private static final float MAX_DISTANCE = 32;
    private static final float PITCH_VARIATION = 0.1f;
    private static final float UNDERWATER_GAIN = 0.6f; // Son moins fort sous l'eau
    private static final float UNDERWATER_GAIN_HF = 0.02f;

    private long device;
    private long context;
    private boolean enabled;
    private final int[] voices = new int[VOICES];
    private int nextVoice;
    private final Map<String, int[]> sounds = new HashMap<>();
    private final Vector3d listener = new Vector3d();
    private final Random random = new Random();
    
    private boolean efx;
    private int lowPass;
    private int reverb;
    private int reverbSlot;
    private boolean underwater;
    private float cave;

    public SoundSystem() {
        try {
            device = alcOpenDevice((ByteBuffer) null);
            if (device == 0) {
                System.out.println("[son] Aucune sortie audio : le jeu sera silencieux");
                return;
            }
            ALCCapabilities capabilities = ALC.createCapabilities(device);
            context = alcCreateContext(device, (IntBuffer) null);
            alcMakeContextCurrent(context);
            AL.createCapabilities(capabilities);
            alDistanceModel(AL_LINEAR_DISTANCE_CLAMPED);
            for (int i = 0; i < VOICES; i++) {
                voices[i] = alGenSources();
                alSourcef(voices[i], AL_REFERENCE_DISTANCE, REFERENCE_DISTANCE);
                alSourcef(voices[i], AL_MAX_DISTANCE, MAX_DISTANCE);
                alSourcef(voices[i], AL_ROLLOFF_FACTOR, 1);
            }
            enabled = true;
            efx = alcIsExtensionPresent(device, "ALC_EXT_EFX") && setUpEffects();
            System.out.println("[son] Sortie audio : " + alcGetString(device, ALC_DEVICE_SPECIFIER)
                    + (efx ? "" : " (sans effets : ni écho, ni son étouffé sous l'eau)"));
        } catch (Throwable t) {
            System.out.println("[son] OpenAL n'a pas pu démarrer (" + t.getMessage() + ") : le jeu sera silencieux");
            enabled = false;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Le filtre et la réverbération.
     */
     private boolean setUpEffects() {
        try {
            lowPass = alGenFilters();
            alFilteri(lowPass, AL_FILTER_TYPE, AL_FILTER_LOWPASS);
            alFilterf(lowPass, AL_LOWPASS_GAIN, UNDERWATER_GAIN);
            alFilterf(lowPass, AL_LOWPASS_GAINHF, UNDERWATER_GAIN_HF);

            // Les réglages pour la grotte des préréglages EFX.
            reverb = alGenEffects();
            alEffecti(reverb, AL_EFFECT_TYPE, AL_EFFECT_REVERB);
            alEffectf(reverb, AL_REVERB_DENSITY, 1.0f);
            alEffectf(reverb, AL_REVERB_DIFFUSION, 1.0f);
            alEffectf(reverb, AL_REVERB_GAIN, 0.45f);
            alEffectf(reverb, AL_REVERB_GAINHF, 1.0f);
            alEffectf(reverb, AL_REVERB_DECAY_TIME, 2.91f);
            alEffectf(reverb, AL_REVERB_DECAY_HFRATIO, 1.3f);
            alEffectf(reverb, AL_REVERB_REFLECTIONS_GAIN, 0.5f);
            alEffectf(reverb, AL_REVERB_REFLECTIONS_DELAY, 0.015f);
            alEffectf(reverb, AL_REVERB_LATE_REVERB_GAIN, 0.7063f);
            alEffectf(reverb, AL_REVERB_LATE_REVERB_DELAY, 0.022f);
            alEffecti(reverb, AL_REVERB_DECAY_HFLIMIT, AL_FALSE);

            reverbSlot = alGenAuxiliaryEffectSlots();
            alAuxiliaryEffectSloti(reverbSlot, AL_EFFECTSLOT_EFFECT, reverb);
            alAuxiliaryEffectSlotf(reverbSlot, AL_EFFECTSLOT_GAIN, 0);
            for (int voice : voices) {
                alSource3i(voice, AL_AUXILIARY_SEND_FILTER, reverbSlot, 0, AL_FILTER_NULL);
            }
            return alGetError() == AL_NO_ERROR;
        } catch (Throwable t) {
            System.out.println("[son] Effets indisponibles (" + t.getMessage() + ")");
            return false;
        }
    }

    public void setEnvironment(boolean underwater, float cave) {
        if (!efx) {
            return;
        }
        if (underwater != this.underwater) {
            this.underwater = underwater;
            for (int voice : voices) {
                alSourcei(voice, AL_DIRECT_FILTER, underwater ? lowPass : AL_FILTER_NULL);
            }
        }
        cave = Math.max(0, Math.min(1, cave));
        if (Math.abs(cave - this.cave) > 0.005f) {
            this.cave = cave;
            alAuxiliaryEffectSlotf(reverbSlot, AL_EFFECTSLOT_GAIN, cave);
        }
    }

    public void setVolume(float volume) {
        if (enabled) {
            alListenerf(AL_GAIN, volume);
        }
    }

    /** L'auditeur suit la caméra. */
    public void setListener(Vector3dc position, Vector3dc forward) {
        listener.set(position);
        if (!enabled) {
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            alListenerfv(AL_ORIENTATION, stack.floats((float) forward.x(), (float) forward.y(), (float) forward.z(),
                    0, 1, 0));
        }
    }

    /** Jouer un son venant de (x, y, z). */
    public void play(String name, double x, double y, double z, float gain) {
        int voice = start(name, gain);
        if (voice != 0) {
            alSourcei(voice, AL_SOURCE_RELATIVE, AL_FALSE);
            alSource3f(voice, AL_POSITION, (float) (x - listener.x), (float) (y - listener.y), (float) (z - listener.z));
            alSourcePlay(voice);
        }
    }

    /** Joueur un son qui vient du joueur lui-même. */
    public void playLocal(String name, float gain) {
        int voice = start(name, gain);
        if (voice != 0) {
            alSourcei(voice, AL_SOURCE_RELATIVE, AL_TRUE);
            alSource3f(voice, AL_POSITION, 0, 0, 0);
            alSourcePlay(voice);
        }
    }

    /** Prépare une voix avec une variante du son. */
    private int start(String name, float gain) {
        if (!enabled || name == null) {
            return 0;
        }
        int[] variants = sounds.computeIfAbsent(name, this::load);
        if (variants.length == 0) {
            return 0;
        }
        int voice = freeVoice();
        alSourceStop(voice);
        alSourcei(voice, AL_BUFFER, variants[random.nextInt(variants.length)]);
        alSourcef(voice, AL_GAIN, gain);
        alSourcef(voice, AL_PITCH, 1 + (random.nextFloat() * 2 - 1) * PITCH_VARIATION);
        return voice;
    }

    /** Une voix devient disponible s'il n'y en a plus, la plus ancienne est interrompue. */
    private int freeVoice() {
        for (int i = 0; i < VOICES; i++) {
            int voice = voices[(nextVoice + i) % VOICES];
            if (alGetSourcei(voice, AL_SOURCE_STATE) != AL_PLAYING) {
                nextVoice = (nextVoice + i + 1) % VOICES;
                return voice;
            }
        }
        int voice = voices[nextVoice];
        nextVoice = (nextVoice + 1) % VOICES;
        return voice;
    }

    /** Charge un fichier ".ogg". */
    private int[] load(String name) {
        List<Integer> buffers = new ArrayList<>();
        Integer single = loadFile("/sounds/" + name + ".ogg");
        if (single != null) {
            buffers.add(single);
        }
        for (int i = 1; ; i++) {
            Integer variant = loadFile("/sounds/" + name + "." + i + ".ogg");
            if (variant == null) {
                break;
            }
            buffers.add(variant);
        }
        if (buffers.isEmpty()) {
            System.err.println("[son] Son introuvable : " + name);
        }
        return buffers.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Décode un OGG en mémoire et le confie à OpenAL. */
    private static Integer loadFile(String path) {
        byte[] bytes;
        try (InputStream in = SoundSystem.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            bytes = in.readAllBytes();
        } catch (IOException e) {
            System.err.println("[son] Lecture impossible : " + path + " (" + e.getMessage() + ")");
            return null;
        }
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer channels = stack.mallocInt(1);
            IntBuffer rate = stack.mallocInt(1);
            ShortBuffer pcm = stb_vorbis_decode_memory(data, channels, rate);
            if (pcm == null) {
                System.err.println("[son] OGG illisible : " + path);
                return null;
            }
            ShortBuffer mono = channels.get(0) == 1 ? pcm : downmix(pcm, channels.get(0));
            int buffer = alGenBuffers();
            alBufferData(buffer, AL_FORMAT_MONO16, mono, rate.get(0));
            if (mono != pcm) {
                MemoryUtil.memFree(mono);
            }
            free(pcm);
            return buffer;
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    /** Moyenen des canaux */
    private static ShortBuffer downmix(ShortBuffer pcm, int channels) {
        int frames = pcm.remaining() / channels;
        ShortBuffer mono = MemoryUtil.memAllocShort(frames);
        for (int f = 0; f < frames; f++) {
            int sum = 0;
            for (int c = 0; c < channels; c++) {
                sum += pcm.get(f * channels + c);
            }
            mono.put(f, (short) (sum / channels));
        }
        return mono;
    }

    public void shutdown() {
        if (!enabled) {
            return;
        }
        for (int voice : voices) {
            alSourceStop(voice);
            alDeleteSources(voice);
        }
        if (efx) {
            alDeleteAuxiliaryEffectSlots(reverbSlot);
            alDeleteEffects(reverb);
            alDeleteFilters(lowPass);
        }
        for (int[] variants : sounds.values()) {
            for (int buffer : variants) {
                alDeleteBuffers(buffer);
            }
        }
        alcMakeContextCurrent(0);
        alcDestroyContext(context);
        alcCloseDevice(device);
        enabled = false;
    }
}
