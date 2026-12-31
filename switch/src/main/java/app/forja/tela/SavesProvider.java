// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** O arquivo de saves que a pessoa compartilha, só para ler e só ele: savesforja-*.zip de Forja/Saves. A permissão é a do próprio Compartilhar, uma vez */
public final class SavesProvider extends ContentProvider {
    static Uri uri(Context c, File zip) { return Uri.parse("content://" + c.getPackageName() + ".saves/" + Uri.encode(zip.getName())); }

    private static File arquivo(Uri u) throws FileNotFoundException {
        String n = u.getLastPathSegment();
        if (u.getPathSegments().size() != 1 || n == null || !n.matches("savesforja-[0-9_-]{1,30}\\.zip")) throw new FileNotFoundException(String.valueOf(u));
        File f = new File(SavesForja.pasta(), n);
        if (!f.isFile()) throw new FileNotFoundException(n);
        return f;
    }

    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String modo) throws FileNotFoundException {
        if (!"r".equals(modo)) throw new SecurityException("só leitura");
        return ParcelFileDescriptor.open(arquivo(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] q, String s, String[] a, String o) {
        File f;
        try { f = arquivo(u); } catch (FileNotFoundException e) { return null; }
        MatrixCursor c = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[] {f.getName(), f.length()});
        return c;
    }
    @Override public String getType(Uri u) { return "application/zip"; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
