package com.kyozx.portalhome;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.*;
import java.util.Objects;
import java.util.function.Consumer;

/** The clock of everything that moves on the home screen. All of it goes by the time that has passed, not by how many pictures were drawn, so it
 *  is as fast on a busy Portal as on an idle one. It keeps to Android's own animation speed: slower there is slower here, and off is still. */
final class Motion {
  private long last; private float dt, pace = 1; private boolean more;
  /** In milliseconds, standing still while nothing is drawn for long. */
  double now = 1;

  /** At the start of every picture. */
  void begin() {
    long t = SystemClock.uptimeMillis();
    float ms = last == 0 ? 16 : Math.max(1, Math.min(34, t - last)); // after a rest the first step is a small one
    last = t; more = false;
    pace = Build.VERSION.SDK_INT >= 33 ? ValueAnimator.getDurationScale() : ValueAnimator.areAnimatorsEnabled() ? 1 : 0;
    dt = pace <= 0 ? 0 : ms / 1000 / pace;
    now += dt * 1000;
  }
  /** Whether another picture is wanted at once. */
  boolean goes() { return more; }
  void more() { more = true; }
  /** From 0 to 1, fast and then gently, over some milliseconds since a moment of this clock. */
  float since(double from, float ms) {
    if (pace <= 0 || from <= 0) return 1;
    float k = (float) (now - from) / ms;
    if (k < 1) more = true;
    return ease(k);
  }
  static float ease(float k) { k = 1 - Math.max(0, Math.min(1, k)); return 1 - k * k * k; }

  /** A number that goes to where it should be like something on a spring that does not swing. It can be sent elsewhere at any moment. */
  final class Spring {
    private final float quick, near; private float speed; private boolean set;
    float at;
    /** quick: 12 is calm, 24 brisk; near: when it has arrived. */
    Spring(float quick, float near) { this.quick = quick; this.near = near; }
    float go(float to) {
      if (!set || pace <= 0) { jump(to); return at; }
      if (at == to && speed == 0) return at;
      float d = at - to, t = (speed + quick * d) * dt, e = (float) Math.exp(-quick * dt);
      at = to + (d + t) * e; speed = (speed - quick * t) * e;
      if (Math.abs(at - to) < near && Math.abs(speed) < near * quick) { at = to; speed = 0; } else more = true;
      return at;
    }
    void jump(float to) { at = to; speed = 0; set = true; }
  }

  /** A frame that glides from one place to the next. */
  final class Glide {
    private final Spring x, y, w, h; private final RectF at = new RectF(); private float far;
    /** far: over a longer way than this it does not glide but is simply there. */
    Glide(float quick, float far) { x = new Spring(quick, 0.3f); y = new Spring(quick, 0.3f); w = new Spring(quick, 0.3f); h = new Spring(quick, 0.3f); this.far = far; }
    RectF go(RectF to) {
      if (Math.abs(x.at - to.left) > far || Math.abs(y.at - to.top) > far) jump(to);
      float l = x.go(to.left), t = y.go(to.top);
      at.set(l, t, l + w.go(to.width()), t + h.go(to.height()));
      return at;
    }
    void jump(RectF to) { x.jump(to.left); y.jump(to.top); w.jump(to.width()); h.jump(to.height()); }
  }

  /** A part of the picture that is kept as it was drawn, and drawn anew only when it is another. */
  static final class Layer {
    final RenderNode node = new RenderNode("layer");
    Layer() { node.setClipToBounds(false); node.setHasOverlappingRendering(false); } // thinner all at once, without a picture of its own in between
    void draw(Canvas c, float tall, boolean anew, Consumer<Canvas> paint) {
      if (anew || !node.hasDisplayList()) record(tall, paint);
      show(c);
    }
    void record(float tall, Consumer<Canvas> paint) {
      node.setPosition(0, 0, 1920, Math.round(tall));
      RecordingCanvas k = node.beginRecording();
      try { paint.accept(k); } finally { node.endRecording(); }
    }
    void show(Canvas c) { if (node.hasDisplayList()) c.drawRenderNode(node); }
    void look(float alpha, float x, float scale) { node.setAlpha(Math.max(0, Math.min(1, alpha))); node.setTranslationX(x); node.setScaleX(scale); node.setScaleY(scale); }
  }

  /** Shows one thing, and when it is to be another, lets the old one go while the new one comes. */
  final class Swap {
    private Layer is = new Layer(), was = new Layer(); private Object key; private double at; private float from, seen; private int way;
    private final float ms, shift, zoom;
    /** shift: how far they move aside; zoom: how much nearer or farther, when the way is a depth. */
    Swap(float ms, float shift, float zoom) { this.ms = ms; this.shift = shift; this.zoom = zoom; }
    /** way: 1 to the next, -1 to the one before, 2 deeper in, -2 out again, 0 in place. */
    void to(Object key, int way) {
      if (Objects.equals(key, this.key)) return;
      boolean first = this.key == null;
      this.key = key;
      Layer l = is; is = was; was = l; is.node.discardDisplayList();
      from = first ? 0 : seen; at = first ? 0 : now; this.way = way;
    }
    void draw(Canvas c, float tall, boolean anew, Consumer<Canvas> paint) { draw(c, tall, anew, 1, paint); }
    /** all: how much of both is to be seen. */
    void draw(Canvas c, float tall, boolean anew, float all, Consumer<Canvas> paint) {
      float k = since(at, ms), line = at <= 0 ? 1 : Math.min(1, (float) (now - at) / ms), side = Math.abs(way) == 1 ? way * shift : 0, deep = Math.abs(way) == 2 ? Math.signum(way) * zoom : 0;
      if (k < 1) { was.look(all * from * (1 - line / 0.3f), -side * 0.5f * k, 1 + deep * k); if (was.node.getAlpha() > 0) was.show(c); }
      else if (was.node.hasDisplayList()) was.node.discardDisplayList(); // it holds on to its pictures
      seen = k >= 1 ? 1 : ease((line - 0.22f) / 0.78f);
      is.look(all * seen, side * (1 - k), 1 - deep * (1 - k));
      is.draw(c, tall, anew, paint);
    }
  }
}
