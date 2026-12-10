package org.mt32.android;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.system.ErrnoException;
import android.system.Os;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class RomLibrary {
    private static final int MAX_ROM_BYTES = 2 * 1024 * 1024;
    private static final String CATALOG = "catalog";
    private static final String ACTIVE = "active";

    static final class Revision {
        final String id;
        final String label;
        final File control;
        final File pcm;

        Revision(String[] info, File control, File pcm) {
            id = info[0];
            label = info[1].replace(" Control ", " ");
            this.control = control;
            this.pcm = pcm;
        }
    }

    private final File files;
    private final File cache;
    private final ContentResolver resolver;
    private final SharedPreferences preferences;

    RomLibrary(Context context) {
        files = context.getFilesDir();
        cache = new File(files, "rom-library");
        resolver = context.getContentResolver();
        preferences = context.getSharedPreferences("rom-library", Context.MODE_PRIVATE);
    }

    List<Revision> revisions() {
        return revisions(preferences.getStringSet(CATALOG, Collections.emptySet()));
    }

    Revision active() {
        String id = preferences.getString(ACTIVE, null);
        if (id != null) {
            Revision selected = revision(id);
            if (selected != null) return selected;
        }
        // Keep the installed ROM pair usable after upgrading from the two-file picker.
        File control = new File(files, "control.rom");
        File pcm = new File(files, "pcm.rom");
        if (!control.isFile() || !pcm.isFile()) return null;
        String[] controlInfo = Synth.identifyRom(control.getAbsolutePath());
        String[] pcmInfo = Synth.identifyRom(pcm.getAbsolutePath());
        if (controlInfo == null || pcmInfo == null || !pcmInfo[0].equals(pcmFor(controlInfo[0]))) {
            return null;
        }
        return new Revision(controlInfo, control, pcm);
    }

    void select(Revision revision) {
        preferences.edit().putString(ACTIVE, revision.id).apply();
    }

    private List<Revision> revisions(Set<String> ids) {
        List<Revision> result = new ArrayList<>();
        for (String id : ids) {
            if (!ids.contains(pcmFor(id))) continue;
            Revision revision = revision(id);
            if (revision != null) result.add(revision);
        }
        Collections.sort(result, (first, second) -> first.label.compareTo(second.label));
        return result;
    }

    private Revision revision(String id) {
        String pcmId = pcmFor(id);
        if (pcmId == null) return null;
        File control = cachedRom(id);
        File pcm = cachedRom(pcmId);
        if (!control.isFile() || !pcm.isFile()) return null;
        String[] info = Synth.identifyRom(control.getAbsolutePath());
        return info == null ? null : new Revision(info, control, pcm);
    }

    private static String pcmFor(String id) {
        if (id.startsWith("ctrl_mt32_")) return "pcm_mt32";
        if (id.startsWith("ctrl_cm32l_") || id.startsWith("ctrl_cm32ln_")) return "pcm_cm32l";
        return null;
    }

    private File cachedRom(String id) {
        return new File(cache, id + ".rom");
    }

    List<Revision> importFolder(Uri folder) throws IOException {
        if (!cache.isDirectory() && !cache.mkdirs() && !cache.isDirectory()) {
            throw new IOException("Could not create ROM storage");
        }
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                folder, DocumentsContract.getTreeDocumentId(folder));
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE};
        Set<String> found = new HashSet<>();
        try (Cursor cursor = resolver.query(children, columns, null, null, null)) {
            if (cursor == null) throw new IOException("Could not read the ROM folder");
            while (cursor.moveToNext()) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Folder scan cancelled");
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(1))
                        || (!cursor.isNull(2) && cursor.getLong(2) > MAX_ROM_BYTES)) continue;
                Uri document = DocumentsContract.buildDocumentUriUsingTree(folder, cursor.getString(0));
                try {
                    String id = importRom(document);
                    if (id != null) found.add(id);
                } catch (IOException ignored) {
                    // A provider can expose files it cannot supply. Continue scanning the folder.
                }
            }
        }
        List<Revision> result = revisions(found);
        if (result.isEmpty()) throw new IOException("No complete ROM pairs found in this folder");
        return result;
    }

    void saveCatalog(List<Revision> revisions) {
        Set<String> ids = new HashSet<>();
        for (Revision revision : revisions) {
            ids.add(revision.id);
            ids.add(pcmFor(revision.id));
        }
        preferences.edit().putStringSet(CATALOG, ids).apply();
    }

    private String importRom(Uri document) throws IOException {
        File temporary = File.createTempFile("scan-", ".rom", cache);
        try {
            try (InputStream input = resolver.openInputStream(document);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                if (input == null) return null;
                int total = 0;
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_ROM_BYTES || Thread.currentThread().isInterrupted()) return null;
                    output.write(buffer, 0, count);
                }
            }
            String[] info = Synth.identifyRom(temporary.getAbsolutePath());
            if (info == null) return null;
            File target = cachedRom(info[0]);
            if (!target.isFile()) {
                try {
                    Os.rename(temporary.getAbsolutePath(), target.getAbsolutePath());
                } catch (ErrnoException error) {
                    throw new IOException("Could not store the ROM", error);
                }
            }
            return info[0];
        } finally {
            temporary.delete();
        }
    }
}
