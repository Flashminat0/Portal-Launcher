package com.kyozx.portalhome;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import java.io.*;

/** Hands one game to an emulator that opens files by address, so the player need not show it the folder first.
 *  It is closed to every app except the one a game was just opened with, and reads only. */
public class Hand extends ContentProvider {
  static Uri uri(Context c, Games.Game g) { return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".games").appendPath("document").appendPath(g.path).build(); }

  private File file(Uri u) throws FileNotFoundException {
    try {
      for (File r : Games.roots()) {
        File root = r.getCanonicalFile(), f = new File(root, u.getLastPathSegment()).getCanonicalFile();
        if (f.getPath().startsWith(root.getPath() + "/") && f.isFile()) return f;
      }
    } catch (IOException | RuntimeException e) { /* said below */ }
    throw new FileNotFoundException(String.valueOf(u));
  }
  @Override public boolean onCreate() { return true; }
  @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    if (!"r".equals(mode)) throw new FileNotFoundException("read only");
    return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
  }
  @Override public Cursor query(Uri u, String[] want, String where, String[] args, String order) {
    File f;
    try { f = file(u); } catch (FileNotFoundException e) { return null; }
    if (want == null) want = new String[] {Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE};
    Object[] row = new Object[want.length];
    for (int i = 0; i < want.length; i++) switch (want[i]) {
      case Document.COLUMN_DISPLAY_NAME: row[i] = f.getName(); break;
      case Document.COLUMN_SIZE: row[i] = f.length(); break;
      case Document.COLUMN_DOCUMENT_ID: row[i] = u.getLastPathSegment(); break;
      case Document.COLUMN_MIME_TYPE: row[i] = getType(u); break;
      case Document.COLUMN_LAST_MODIFIED: row[i] = f.lastModified(); break;
      case Document.COLUMN_FLAGS: row[i] = 0; break;
      default: row[i] = null;
    }
    MatrixCursor c = new MatrixCursor(want, 1);
    c.addRow(row);
    return c;
  }
  @Override public String getType(Uri u) { return "application/octet-stream"; }
  @Override public Uri insert(Uri u, ContentValues v) { return null; }
  @Override public int delete(Uri u, String s, String[] a) { return 0; }
  @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
