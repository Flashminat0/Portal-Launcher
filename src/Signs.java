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
      case Quick.SOUND: c.drawCircle(8.5f, 12, 5, p); c.drawCircle(8.5f, 12, 1.2f, p); c.drawArc(6, 5.5f, 19, 18.5f, -42, 84, false, p); c.drawArc(4, 2, 22.5f, 22, -42, 84, false, p); break; // a button that is heard
      case Quick.MUSIC: line(c, p, 9, 18, 9, 6, 19, 4, 19, 16); c.drawCircle(6.5f, 18, 2.5f, p); c.drawCircle(16.5f, 16, 2.5f, p); break;
      case Quick.TOUCH: c.drawRoundRect(8, 4, 16, 20, 2, 2, p); line(c, p, 4.5f, 8, 4.5f, 16); line(c, p, 19.5f, 8, 19.5f, 16); line(c, p, 1.8f, 10, 1.8f, 14); line(c, p, 22.2f, 10, 22.2f, 14); break;
      case Quick.LAMP: c.drawArc(6, 3, 18, 15, 130, 280, false, p); line(c, p, 8.2f, 13.7f, 9, 16, 15, 16, 15.8f, 13.7f); line(c, p, 9.5f, 19, 14.5f, 19); line(c, p, 10.5f, 21.5f, 13.5f, 21.5f); break;
      case Quick.KEYS: c.drawRoundRect(2.5f, 6, 21.5f, 18, 2, 2, p); for (int x = 6; x < 19; x += 3) c.drawPoint(x, 10, p); line(c, p, 8, 14, 16, 14); break;
      case Quick.HOLD: line(c, p, 3.5f, 12, 12, 4, 20.5f, 12); line(c, p, 6, 10, 6, 20, 18, 20, 18, 10); break;
      case Quick.WALL: c.drawRoundRect(3, 5, 21, 19, 2, 2, p); c.drawCircle(8.5f, 10, 1.5f, p); line(c, p, 4, 18, 10, 13, 14, 16, 17, 14, 21, 17); break;
      case Quick.SETTINGS: c.drawCircle(12, 12, 3.4f, p); for (int i = 0; i < 8; i++) { float x = (float) Math.cos(Math.PI * i / 4), y = (float) Math.sin(Math.PI * i / 4); c.drawLine(12 + x * 6.4f, 12 + y * 6.4f, 12 + x * 9, 12 + y * 9, p); } c.drawCircle(12, 12, 6.4f, p); break;
      case Quick.SLEEP: c.drawArc(4.5f, 5, 19.5f, 20, -55, 290, false, p); line(c, p, 12, 3, 12, 11); break;
      case Quick.SYNC: c.drawArc(4.5f, 4.5f, 19.5f, 19.5f, 200, 130, false, p); c.drawArc(4.5f, 4.5f, 19.5f, 19.5f, 20, 130, false, p); line(c, p, 19.5f, 4.5f, 18.6f, 8.4f, 14.6f, 7.6f); line(c, p, 4.5f, 19.5f, 5.4f, 15.6f, 9.4f, 16.4f); break;
      default: line(c, p, 12, 4, 12, 15); line(c, p, 7, 10, 12, 15, 17, 10); line(c, p, 5, 20, 19, 20);
    }
    p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT); p.setStrokeJoin(Paint.Join.MITER);
    c.restore();
  }
  /** A console, for its tab: its shape, in a square of 24. */
  static void console(Canvas c, Paint p, String id, float cx, float cy, float size, int color) {
    c.save(); c.translate(cx - size / 2, cy - size / 2); c.scale(size / 24, size / 24);
    p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.7f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color);
    switch (id) {
      case "gb": c.drawRoundRect(5.5f, 2, 18.5f, 22, 2, 2, p); c.drawRect(8, 4.8f, 16, 11, p); cross(c, p, 9.2f, 16); c.drawPoint(14, 16.8f, p); c.drawPoint(16, 15.2f, p); break;
      case "gbc": c.drawRoundRect(5.5f, 2, 18.5f, 22, 3.6f, 3.6f, p); c.drawRoundRect(7.9f, 4.6f, 16.1f, 11.2f, 1.4f, 1.4f, p); line(c, p, 10.4f, 13.2f, 13.6f, 13.2f); cross(c, p, 9.2f, 16.8f); c.drawPoint(13.9f, 17.6f, p); c.drawPoint(16, 16, p); break;
      case "nes": c.drawRoundRect(1.6f, 7, 22.4f, 17, 1.2f, 1.2f, p); cross(c, p, 5.8f, 12); line(c, p, 9.8f, 13.4f, 12.4f, 13.4f); c.drawPoint(15.8f, 13.2f, p); c.drawPoint(19, 13.2f, p); break;
      case "snes": c.drawRoundRect(1.4f, 6.8f, 22.6f, 17.2f, 5.2f, 5.2f, p); cross(c, p, 6.4f, 12); c.drawPoint(17.4f, 9.9f, p); c.drawPoint(15.3f, 12, p); c.drawPoint(19.5f, 12, p); c.drawPoint(17.4f, 14.1f, p); break;
      case "n64": path.rewind(); path.moveTo(3, 7); path.quadTo(12, 4.4f, 21, 7); path.lineTo(22.2f, 16.4f); path.quadTo(20.6f, 19.6f, 19, 16.8f); path.lineTo(17.4f, 13); path.lineTo(14, 13.6f); path.lineTo(13.5f, 19); path.quadTo(12, 21.8f, 10.5f, 19); path.lineTo(10, 13.6f); path.lineTo(6.6f, 13); path.lineTo(5, 16.8f); path.quadTo(3.4f, 19.6f, 1.8f, 16.4f); path.close(); c.drawPath(path, p); cross(c, p, 6.6f, 9.8f); c.drawPoint(12, 10.4f, p); c.drawPoint(16.6f, 10.4f, p); c.drawPoint(18.4f, 8.9f, p); break;
      case "virtualboy": c.drawRoundRect(2.6f, 4, 21.4f, 13.2f, 3, 3, p); c.drawCircle(8.2f, 8.6f, 2, p); c.drawCircle(15.8f, 8.6f, 2, p); line(c, p, 12, 13.2f, 12, 17); line(c, p, 7, 20.6f, 12, 17, 17, 20.6f); break;
      case "pokemini": c.drawRoundRect(4.6f, 3.4f, 19.4f, 20.6f, 4.6f, 4.6f, p); c.drawRect(8.2f, 6.4f, 15.8f, 12, p); cross(c, p, 8.8f, 16); c.drawPoint(13.8f, 17, p); c.drawPoint(15.8f, 15.2f, p); break;
      case "gba": path.rewind(); path.moveTo(4, 7); path.quadTo(12, 4.6f, 20, 7); path.quadTo(23, 8, 22.6f, 13); path.quadTo(22, 18, 19, 18); path.lineTo(5, 18); path.quadTo(2, 18, 1.4f, 13); path.quadTo(1, 8, 4, 7); path.close(); c.drawPath(path, p); c.drawRect(7.6f, 8.6f, 16.4f, 14.8f, p); cross(c, p, 4.6f, 11.4f); c.drawPoint(18.8f, 12.2f, p); c.drawPoint(20.4f, 10.8f, p); break;
      case "nds": c.drawRoundRect(3.5f, 2.5f, 20.5f, 11.4f, 1.6f, 1.6f, p); c.drawRect(8, 4.4f, 16, 9.6f, p); c.drawRoundRect(3.5f, 12.6f, 20.5f, 21.5f, 1.6f, 1.6f, p); c.drawRect(8, 14.4f, 16, 19.6f, p); c.drawPoint(5.8f, 17, p); c.drawPoint(18.2f, 17, p); break;
      case "n3ds": c.drawRoundRect(2.5f, 2.5f, 21.5f, 11.4f, 1.6f, 1.6f, p); c.drawRect(5, 4.4f, 19, 9.6f, p); c.drawRoundRect(2.5f, 12.6f, 21.5f, 21.5f, 1.6f, 1.6f, p); c.drawRect(8.4f, 14.4f, 15.6f, 19.6f, p); c.drawCircle(5.4f, 15.6f, 1.1f, p); c.drawPoint(5.4f, 19, p); c.drawPoint(18.6f, 17, p); break;
      case "psp": c.drawRoundRect(1.2f, 6, 22.8f, 18, 5.4f, 5.4f, p); c.drawRect(6.4f, 8, 17.6f, 16, p); c.drawPoint(3.8f, 11.4f, p); c.drawPoint(3.8f, 14, p); c.drawPoint(20.2f, 10.8f, p); c.drawPoint(20.2f, 13.4f, p); break;
      case "apps": for (int i = 0; i < 4; i++) { float x = 4 + i % 2 * 9, y = 4 + i / 2 * 9; c.drawRoundRect(x, y, x + 7, y + 7, 1.8f, 1.8f, p); } break;
      default: path.rewind(); path.moveTo(7, 7); path.lineTo(17, 7); path.quadTo(21, 7, 22, 13); path.quadTo(22.8f, 18, 20, 18); path.quadTo(18, 18, 16, 15); path.lineTo(8, 15); path.quadTo(6, 18, 4, 18); path.quadTo(1.2f, 18, 2, 13); path.quadTo(3, 7, 7, 7); path.close(); c.drawPath(path, p); cross(c, p, 7.6f, 11); c.drawPoint(15.4f, 12, p); c.drawPoint(17.4f, 10.2f, p); // a controller, for all of them
    }
    p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT); p.setStrokeJoin(Paint.Join.MITER);
    c.restore();
  }
  private static void cross(Canvas c, Paint p, float x, float y) { c.drawLine(x - 1.3f, y, x + 1.3f, y, p); c.drawLine(x, y - 1.3f, x, y + 1.3f, p); }
  private static final Path path = new Path();
  private static void line(Canvas c, Paint p, float... at) { path.rewind(); path.moveTo(at[0], at[1]); for (int i = 2; i < at.length; i += 2) path.lineTo(at[i], at[i + 1]); c.drawPath(path, p); }
}
