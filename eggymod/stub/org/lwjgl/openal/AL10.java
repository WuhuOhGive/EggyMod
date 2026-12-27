package org.lwjgl.openal;

import java.nio.ByteBuffer;

/** Compile-time stub for LWJGL 3's org.lwjgl.openal.AL10 (provided by Minecraft at runtime). */
public class AL10 {
    public static final int AL_FALSE = 0;
    public static final int AL_TRUE = 1;
    public static final int AL_NO_ERROR = 0;
    public static final int AL_SOURCE_RELATIVE = 0x202;
    public static final int AL_POSITION = 0x1004;
    public static final int AL_LOOPING = 0x1007;
    public static final int AL_BUFFER = 0x1009;
    public static final int AL_GAIN = 0x100A;
    public static final int AL_SOURCE_STATE = 0x1010;
    public static final int AL_PLAYING = 0x1012;
    public static final int AL_ROLLOFF_FACTOR = 0x1020;
    public static final int AL_FORMAT_MONO16 = 0x1101;
    public static final int AL_FORMAT_STEREO16 = 0x1102;

    public static int alGenBuffers() { return 0; }
    public static void alDeleteBuffers(int buffer) { }
    public static void alBufferData(int buffer, int format, ByteBuffer data, int frequency) { }
    public static boolean alIsBuffer(int buffer) { return false; }

    public static int alGenSources() { return 0; }
    public static void alDeleteSources(int source) { }
    public static boolean alIsSource(int source) { return false; }
    public static int alGetSourcei(int source, int param) { return 0; }
    public static void alSourcei(int source, int param, int value) { }
    public static void alSourcef(int source, int param, float value) { }
    public static void alSource3f(int source, int param, float v1, float v2, float v3) { }
    public static void alSourcePlay(int source) { }
    public static void alSourceStop(int source) { }
    public static void alSourceRewind(int source) { }
    public static int alGetError() { return 0; }
}
