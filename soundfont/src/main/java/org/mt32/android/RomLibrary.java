package org.mt32.android;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class RomLibrary {
    static final class Revision {
        final String id;
        final String label;
        final File file;

        Revision(String id, String label, File file) {
            this.id = id;
            this.label = label;
            this.file = file;
        }
    }

    private final File directory;
    private final SharedPreferences preferences;
    private final ContentResolver resolver;

    RomLibrary(Context context) {
        directory = new File(context.getFilesDir(), "soundfonts");
        preferences = context.getSharedPreferences("soundfonts", Context.MODE_PRIVATE);
        resolver = context.getContentResolver();
    }

    private Revision revision(String id) {
        if (id == null || !id.matches("[0-9a-f]{64}")) return null;
        File file = fileFor(id);
        String label = preferences.getString("label-" + id, null);
        return file.isFile() && label != null ? new Revision(id, label, file) : null;
    }

    List<Revision> revisions() {
        List<Revision> result = new ArrayList<>();
        for (String id : preferences.getStringSet("catalog", Collections.emptySet())) {
            Revision item = revision(id);
            if (item != null) result.add(item);
        }
        Collections.sort(result, (first, second) -> first.label.compareToIgnoreCase(second.label));
        return result;
    }

    Revision active() { return revision(preferences.getString("active", null)); }

    void select(Revision revision) { preferences.edit().putString("active", revision.id).apply(); }

    void saveCatalog(List<Revision> revisions) {
        SharedPreferences.Editor editor = preferences.edit();
        Set<String> ids = new HashSet<>();
        for (Revision revision : revisions) {
            ids.add(revision.id);
            editor.putString("label-" + revision.id, revision.label);
        }
        editor.putStringSet("catalog", ids).apply();
    }

    List<Revision> importFolder(Uri selection) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create SoundFont storage");
        }
        Map<String, Revision> result = new LinkedHashMap<>();
        for (Revision item : revisions()) result.put(item.id, item);
        if (DocumentsContract.isTreeUri(selection)) {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(selection,
                    DocumentsContract.getTreeDocumentId(selection));
            String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME};
            int imported = 0;
            try (Cursor cursor = resolver.query(children, columns, null, null, null)) {
                if (cursor == null) throw new IOException("Could not read the SoundFont folder");
                while (cursor.moveToNext()) {
                    String name = cursor.getString(1);
                    if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".sf2")) continue;
                    Uri document = DocumentsContract.buildDocumentUriUsingTree(selection, cursor.getString(0));
                    Revision item = importFile(document, name);
                    result.put(item.id, item);
                    imported++;
                }
            }
            if (imported == 0) throw new IOException("No SF2 files found in this folder");
        } else {
            Revision item = importFile(selection, displayName(selection));
            result.put(item.id, item);
        }
        List<Revision> sorted = new ArrayList<>(result.values());
        Collections.sort(sorted, (first, second) -> first.label.compareToIgnoreCase(second.label));
        return sorted;
    }

    private String displayName(Uri document) {
        try (Cursor cursor = resolver.query(document, new String[] {OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        }
        return "SoundFont.sf2";
    }

    private Revision importFile(Uri document, String name) throws IOException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }

        File staging = File.createTempFile("import-", ".tmp", directory);
        try {
            try (InputStream source = resolver.openInputStream(document)) {
                if (source == null) throw new IOException("Could not open " + name);
                try (DigestInputStream stream = new DigestInputStream(source, digest);
                     FileOutputStream output = new FileOutputStream(staging)) {
                    byte[] header = new byte[12];
                    new java.io.DataInputStream(stream).readFully(header);
                    if (!"RIFF".equals(new String(header, 0, 4, java.nio.charset.StandardCharsets.US_ASCII))
                            || !"sfbk".equals(new String(header, 8, 4, java.nio.charset.StandardCharsets.US_ASCII))) {
                        throw new IOException(name + " is not a SoundFont bank");
                    }
                    output.write(header);
                    byte[] buffer = new byte[65536];
                    int count;
                    while ((count = stream.read(buffer)) != -1) {
                        if (Thread.currentThread().isInterrupted()) throw new IOException("Import cancelled");
                        output.write(buffer, 0, count);
                    }
                }
            }
            StringBuilder id = new StringBuilder(64);
            for (byte value : digest.digest()) id.append(String.format(Locale.ROOT, "%02x", value & 255));
            String key = id.toString();
            File target = fileFor(key);
            if (!target.isFile()) {
                try { Os.rename(staging.getAbsolutePath(), target.getAbsolutePath()); }
                catch (ErrnoException error) { throw new IOException("Could not store " + name, error); }
            }
            return new Revision(key, name.replaceFirst("(?i)\\.sf2$", ""), target);
        } finally {
            staging.delete();
        }
    }

    private File fileFor(String id) { return new File(directory, id + ".sf2"); }
}
