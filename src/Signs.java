package com.kyozx.portalhome;

import android.graphics.*;

/** The small signs of the quick panel, thin lines in a square of 24, drawn so they weigh nothing. */
final class Signs {
  static void draw(Canvas c, Paint p, int row, float cx, float cy, float size) {
    c.save(); c.translate(cx - size / 2, cy - size / 2); c.scale(size / 24, size / 24);
    p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(0xE6FFFFFF);
    switch (row) {
      case Quick.VOLUME: line(c, p, 8, 9, 4, 9, 4, 15, 8, 15, 13, 19, 13, 5, 8, 9); c.drawArc(9.35f, 8, 17.35f, 16, -48, 96, false, p); c.drawArc(4.7f, 4, 20.7f, 20, -43, 86, false, p); break;
      case Quick.LIGHT: c.drawCircle(12, 12, 4, p);
        for (int i = 0; i < 8; i++) { float a = (float) Math.cos(Math.PI * i / 4), b = (float) Math.sin(Math.PI * i / 4); c.drawLine(12 + a * 7.2f, 12 + b * 7.2f, 12 + a * 9.2f, 12 + b * 9.2f, p); } break;
      case Quick.BLUETOOTH: line(c, p, 7, 7, 17, 17, 12, 21, 12, 3, 17, 7, 7, 17); break;
      case Quick.WIFI: for (float r = 4.5f; r < 15; r += 4.6f) c.drawArc(12 - r, 19 - r, 12 + r, 19 + r, 225, 90, false, p); c.drawCircle(12, 19, .7f, p); break;
      case Quick.SOUND: line(c, p, 9, 18, 9, 6, 19, 4, 19, 16); c.drawCircle(6.5f, 18, 2.5f, p); c.drawCircle(16.5f, 16, 2.5f, p); break;
      case Quick.TOUCH: c.drawRoundRect(8, 4, 16, 20, 2, 2, p); line(c, p, 4.5f, 8, 4.5f, 16); line(c, p, 19.5f, 8, 19.5f, 16); line(c, p, 1.8f, 10, 1.8f, 14); line(c, p, 22.2f, 10, 22.2f, 14); break;
      case Quick.LAMP: c.drawArc(6, 3, 18, 15, 130, 280, false, p); line(c, p, 8.2f, 13.7f, 9, 16, 15, 16, 15.8f, 13.7f); line(c, p, 9.5f, 19, 14.5f, 19); line(c, p, 10.5f, 21.5f, 13.5f, 21.5f); break;
      case Quick.KEYS: c.drawRoundRect(2.5f, 6, 21.5f, 18, 2, 2, p); for (int x = 6; x < 19; x += 3) c.drawPoint(x, 10, p); line(c, p, 8, 14, 16, 14); break;
      case Quick.WALL: c.drawRoundRect(3, 5, 21, 19, 2, 2, p); c.drawCircle(8.5f, 10, 1.5f, p); line(c, p, 4, 18, 10, 13, 14, 16, 17, 14, 21, 17); break;
      case Quick.SYNC: c.drawArc(4.5f, 4.5f, 19.5f, 19.5f, 200, 130, false, p); c.drawArc(4.5f, 4.5f, 19.5f, 19.5f, 20, 130, false, p); line(c, p, 19.5f, 4.5f, 18.6f, 8.4f, 14.6f, 7.6f); line(c, p, 4.5f, 19.5f, 5.4f, 15.6f, 9.4f, 16.4f); break;
      default: line(c, p, 12, 4, 12, 15); line(c, p, 7, 10, 12, 15, 17, 10); line(c, p, 5, 20, 19, 20);
    }
    p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT); p.setStrokeJoin(Paint.Join.MITER);
    c.restore();
  }
  private static final Path path = new Path();
  private static void line(Canvas c, Paint p, float... at) { path.rewind(); path.moveTo(at[0], at[1]); for (int i = 2; i < at.length; i += 2) path.lineTo(at[i], at[i + 1]); c.drawPath(path, p); }
}
