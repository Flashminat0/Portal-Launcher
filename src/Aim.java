package com.kyozx.portalhome;

/** Turns of the Portal into steps of the pointer. Knows which way is up, so it is right lying flat, upright and between, and learns
 *  what the sensor says while nothing moves (over a degree a second here), so the pointer does not wander. */
final class Aim {
  private static final float WIDE = 1250; // knob: keyboard units for a radian; the whole keyboard is about 40 degrees
  private static final float STILL = .05f, SOFT = .035f; // radians a second: learnt as rest below the first, slowed below the second
  final float[] rest = new float[3], up = new float[3];
  private final float[] calm = new float[3];
  float dx, dy;

  /** However it is held now is the middle; what is known of the sensor's rest stays. */
  void start() { java.util.Arrays.fill(up, 0); java.util.Arrays.fill(calm, 0); }
  void gravity(float x, float y, float z) {
    float n = (float) Math.sqrt(x * x + y * y + z * z); if (n < 1e-3f) return;
    float k = up[0] == 0 && up[1] == 0 && up[2] == 0 ? 1 : .04f;
    up[0] += (x / n - up[0]) * k; up[1] += (y / n - up[1]) * k; up[2] += (z / n - up[2]) * k;
  }
  void turn(float x, float y, float z, float dt) {
    float[] g = {x - rest[0], y - rest[1], z - rest[2]};
    if (g[0] * g[0] + g[1] * g[1] + g[2] * g[2] < STILL * STILL) for (int i = 0; i < 3; i++) rest[i] += g[i] * Math.min(1, dt * 1.5f);
    float k = Math.min(1, dt / .025f);
    for (int i = 0; i < 3; i++) calm[i] += (g[i] - calm[i]) * k;
    float level = calm[1] * up[1] + calm[2] * up[2], side = (float) Math.hypot(calm[1], calm[2]); // turning like a wheel counts too
    float yaw = Math.signum(level) * Math.min(Math.abs(level) * 1.41f, side), pitch = calm[0];
    float speed = (float) Math.hypot(yaw, pitch), soft = Math.min(1, speed / SOFT) * WIDE * dt;
    dx = -yaw * soft; dy = -pitch * soft;
  }

  public static void main(String[] a) {
    float dt = .008f, d = (float) Math.PI / 180;
    Aim m = new Aim(); m.gravity(0, 1, 0); float x = 0, y = 0;
    for (int i = 0; i < 250; i++) m.turn(1.2f * d, .4f * d, -1.2f * d, dt); // two seconds of rest, as measured on a Portal
    for (int i = 0; i < 1250; i++) { m.turn(1.2f * d, .4f * d, -1.2f * d, dt); x += m.dx; y += m.dy; }
    check("ten seconds at rest", Math.hypot(x, y) < 5, x, y);
    float[][] ups = {{0, 1, 0}, {0, .7f, -.7f}, {0, 0, -1}};
    for (float[] u : ups) { // 20 degrees to the left about the true vertical, however it is held
      m = new Aim(); m.gravity(u[0], u[1], u[2]); x = y = 0;
      for (int i = 0; i < 63; i++) { m.turn(0, 40 * d * u[1], 40 * d * u[2], dt); x += m.dx; y += m.dy; }
      check("left, up is " + java.util.Arrays.toString(u), x < -370 && x > -470 && Math.abs(y) < 5, x, y);
    }
    m = new Aim(); m.gravity(0, 1, 0); y = 0; for (int i = 0; i < 63; i++) { m.turn(20 * d, 0, 0, dt); y += m.dy; }
    check("tipped back goes up", y < -170, 0, y);
  }
  private static void check(String what, boolean ok, float x, float y) { System.out.printf("%s %s (%.1f, %.1f)%n", ok ? "ok " : "BAD", what, x, y); }
}
