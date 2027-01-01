package com.kyozx.portalhome;

import android.content.*;
import android.media.*;

/** Plays the quiet music of the home screen. It comes in slowly and goes at once when it is not wanted, and it keeps silent while another app
 *  has music on. While it is silent its thread sleeps and the speaker is let go. */
final class Tune {
  private static final int BLOCK = 2048;
  private static final float LOUD = 1.25f; // knob: how loud under the button sounds
  private final SharedPreferences kept; private final AudioManager audio;
  volatile boolean on;
  private boolean wanted, closed; // both guarded by this
  Tune(Context c) {
    kept = c.getSharedPreferences("feel", 0); audio = c.getSystemService(AudioManager.class);
    on = kept.getBoolean("music", true);
    Thread t = new Thread(this::run, "tune"); t.setDaemon(true); t.setPriority(Thread.NORM_PRIORITY + 1); t.start();
  }
  void set(boolean on) { this.on = on; kept.edit().putBoolean("music", on).apply(); }
  /** Said again and again; only a change matters. */
  synchronized void want(boolean play) { play &= on; if (play != wanted) { wanted = play; notifyAll(); } }
  synchronized void close() { closed = true; wanted = false; notifyAll(); }
  private synchronized boolean wanted() { return wanted; }
  /** Waits until it is to play; false when it is over for good. */
  private synchronized boolean sleep(long ms) throws InterruptedException { if (ms > 0 && !closed) wait(ms); while (!wanted && !closed) wait(); return !closed; }

  private void run() {
    Air air = new Air(System.nanoTime());
    float[] made = new float[BLOCK * 2]; short[] pcm = new short[BLOCK * 2];
    try {
      while (sleep(700)) { // not for a screen that is only passed by
        if (audio.isMusicActive()) { Thread.sleep(1500); continue; }
        AudioTrack t = null;
        try {
          t = track(); t.setVolume(0); t.play();
          float loud = 0;
          while (wanted()) {
            air.fill(made, BLOCK);
            for (int i = 0; i < pcm.length; i++) pcm[i] = (short) (Math.max(-1, Math.min(1, made[i] * LOUD)) * 32767);
            if (t.write(pcm, 0, pcm.length) < 0) break; // the sound system started again
            if (loud < 1) t.setVolume((loud = Math.min(1, loud + BLOCK / (3f * Air.RATE))) * loud);
          }
          for (float v = loud; v > 0; v -= 0.12f) { t.setVolume(v * v); Thread.sleep(30); }
        } catch (RuntimeException e) { android.util.Log.w("Tune", e); Thread.sleep(3000); }
        finally { if (t != null) { try { t.pause(); t.flush(); } catch (IllegalStateException e) { /* it never began */ } t.release(); } }
      }
    } catch (InterruptedException e) { /* over */ }
  }
  private static AudioTrack track() {
    int least = AudioTrack.getMinBufferSize(Air.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
    return new AudioTrack.Builder()
        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(new AudioFormat.Builder().setSampleRate(Air.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(least, BLOCK * 4 * 4)).build();
  }
}
