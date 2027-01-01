package com.kyozx.portalhome;

import android.content.*;
import android.util.Base64;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.PKCS8EncodedKeySpec;

/** Starts the one helper that may do what Android lets no app do: give the controller's light a colour. The Portal's own debugging port is asked for
 *  it, with a key of this app's own, which the player allows once in Android's own question. The port is an administrator's only for the moment it
 *  takes. The helper listens to this app alone, and all it understands is three numbers. It lasts until the Portal is started again. In the same
 *  moment the storage Q-HEN adds is made to be seen by apps again, which a restart of some versions forgets. */
final class Admin {
  static final int READY = 0, NO_PORT = 1, NOT_ALLOWED = 2, NO_ROOT = 3, FAILED = 4;
  private static final int PORT = 5555, CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, WRTE = 0x45545257, CLSE = 0x45534c43;
  private final Context c; private final File pipe;
  Admin(Context c) { this.c = c; pipe = new File(c.getFilesDir(), "light"); }

  /** What the helper is: nothing of it can be changed from outside, since it is handed over whole. */
  private String helper() {
    String dir = c.getFilesDir().getPath();
    return "D=" + dir + "; F=$D/light; U=$(stat -c %u $D); rm -f $F; mkfifo $F; chown $U:$U $F; chmod 600 $F; chcon $(ls -dZ $D | cut -d\" \" -f1) $F; "
        + "echo $$ > /sys/fs/cgroup/cgroup.procs; exec 3<>$F; "
        + "while read -r c <&3; do case \"$c\" in back) getprop persist.sys.qhen.lightbar > /sys/kernel/qhen/lightbar;; *[!0-9,]*|\"\") ;; *,*,*) echo \"$c\" > /sys/kernel/qhen/lightbar;; esac; done";
  }
  private static final String EXTRA = "E=/mnt/pass_through/0/emulated/0/Extra; Q=/system/etc/qhen.sh; if [ -f $Q ] && grep -q mount-extra $Q && ! grep -q \" $E \" /proc/mounts; then "
      + "grep -q \" /data/media/0/Extra \" /proc/mounts || sh $Q mount-extra; grep -q \" $E \" /proc/mounts || { grep -q \" /data/media/0/Extra \" /proc/mounts && mount --bind /data/media/0/Extra $E; }; fi";
  /** asked: the player is there to answer Android's question. Not on the main thread. */
  int start(boolean asked) {
    try {
      boolean was;
      try (Line l = new Line(asked ? 60_000 : 3000)) {
        was = l.ask("shell:id -u").trim().equals("0");
        if (!was && l.ask("root:").contains("cannot")) return NO_ROOT;
      }
      for (int i = 0; ; i++) { // the port is away for a moment
        Thread.sleep(700);
        try (Line l = new Line(3000)) {
          if (!l.ask("shell:id -u").trim().equals("0")) { if (i < 8) continue; return NO_ROOT; }
          l.ask("shell:pkill -f '^sh -c D=" + c.getFilesDir().getPath() + "'; setsid nohup sh -c '" + helper() + "' >/dev/null 2>&1 </dev/null & sleep 0.5");
          l.ask("shell:" + EXTRA);
          if (!was) l.ask("unroot:");
          return pipe.exists() ? READY : FAILED;
        } catch (EOFException | SocketException e) { if (i > 8) throw e; }
      }
    } catch (ConnectException e) { return NO_PORT; }
    catch (SocketTimeoutException e) { return NOT_ALLOWED; }
    catch (IOException | GeneralSecurityException | InterruptedException | RuntimeException e) { android.util.Log.w("Admin", e); return FAILED; }
  }

  /** A connection to the debugging port, which takes one question after the other. */
  private final class Line implements Closeable {
    private final Socket s = new Socket(); private final DataInputStream in; private final OutputStream out; private int next = 1;
    private int a, b; private byte[] data;
    Line(int wait) throws IOException, GeneralSecurityException {
      s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 2000); s.setSoTimeout(5000); s.setTcpNoDelay(true);
      in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = s.getOutputStream();
      send(CNXN, 0x01000000, 4096, "host::\0".getBytes(StandardCharsets.UTF_8));
      KeyPair k = key();
      for (int tries = 0; ; tries++) {
        int what = read();
        if (what == CNXN) break;
        if (what != AUTH || tries > 1) throw new IOException("not the debugging port");
        if (tries == 0) { Signature g = Signature.getInstance("NONEwithRSA"); g.initSign(k.getPrivate()); g.update(SHA1); g.update(data); send(AUTH, 2, 0, g.sign()); }
        else { if (wait < 10_000) throw new SocketTimeoutException("not allowed yet"); send(AUTH, 3, 0, (Base64.encodeToString(wire((RSAPublicKey) k.getPublic()), Base64.NO_WRAP) + " launcher@portal\0").getBytes(StandardCharsets.UTF_8)); s.setSoTimeout(wait); } // now Android asks the player
      }
      s.setSoTimeout(6000);
    }
    String ask(String what) throws IOException {
      int me = next++, other = 0;
      StringBuilder got = new StringBuilder();
      send(OPEN, me, 0, (what + "\0").getBytes(StandardCharsets.UTF_8));
      try {
        while (true) {
          int m = read();
          if (b != me) continue;
          if (m == OKAY) other = a;
          else if (m == WRTE) { got.append(new String(data, StandardCharsets.UTF_8)); send(OKAY, me, a, new byte[0]); }
          else if (m == CLSE) { send(CLSE, me, other, new byte[0]); return got.toString(); }
        }
      } catch (EOFException | SocketException e) { if (what.startsWith("root") || what.startsWith("unroot")) return got.toString(); throw e; } // it starts itself again
    }
    private void send(int what, int a, int b, byte[] d) throws IOException {
      int sum = 0; for (byte x : d) sum += x & 255;
      ByteBuffer m = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN).putInt(what).putInt(a).putInt(b).putInt(d.length).putInt(sum).putInt(~what).put(d);
      out.write(m.array()); out.flush();
    }
    private int read() throws IOException {
      byte[] h = new byte[24]; in.readFully(h);
      ByteBuffer m = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
      int what = m.getInt(); a = m.getInt(); b = m.getInt(); int n = m.getInt();
      if (n < 0 || n > 1 << 20) throw new IOException("not the debugging port");
      data = new byte[n]; in.readFully(data);
      return what;
    }
    @Override public void close() throws IOException { s.close(); }
  }
  private static final byte[] SHA1 = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14}; // says what kind of sum follows

  /** This app's own key, made once and never shown to anyone. */
  private KeyPair key() throws IOException, GeneralSecurityException {
    File f = new File(c.getFilesDir(), "admin.key");
    KeyFactory make = KeyFactory.getInstance("RSA");
    if (f.isFile()) {
      RSAPrivateCrtKey k = (RSAPrivateCrtKey) make.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(f.toPath())));
      return new KeyPair(make.generatePublic(new java.security.spec.RSAPublicKeySpec(k.getModulus(), k.getPublicExponent())), k);
    }
    KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
    KeyPair k = g.generateKeyPair();
    Files.write(f.toPath(), k.getPrivate().getEncoded());
    return k;
  }
  /** The way the debugging port wants a public key: its numbers from the smallest part up, and two more that save it work. */
  private static byte[] wire(RSAPublicKey k) {
    BigInteger n = k.getModulus(), word = BigInteger.ONE.shiftLeft(32);
    ByteBuffer o = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN);
    o.putInt(64).putInt(word.subtract(n.modInverse(word)).intValue());
    for (BigInteger x : new BigInteger[] {n, BigInteger.ONE.shiftLeft(4096).mod(n)}) { byte[] b = x.toByteArray(); for (int i = 0; i < 256; i++) o.put(i < b.length ? b[b.length - 1 - i] : 0); }
    return o.putInt(k.getPublicExponent().intValue()).array();
  }
}
