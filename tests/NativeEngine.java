package studio.pocket;

// Exercise the exported JNI symbol on Linux before packaging for Android.
class NativeEngine {
    native long frameAtTick(long tick, int bpm, int rate);

    public static void main(String[] args) {
        System.loadLibrary("pocket");
        NativeEngine engine = new NativeEngine();
        for (int rate : new int[]{44100, 48000, 96000}) {
            for (int bpm = 20; bpm <= 400; bpm++) {
                if (engine.frameAtTick(960L * bpm, bpm, rate) != 60L * rate) {
                    throw new AssertionError("Incorrect timing at " + bpm + " BPM");
                }
            }
        }
    }
}
