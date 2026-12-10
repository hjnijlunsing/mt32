package org.mt32.android;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.system.ErrnoException;
import android.system.Os;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class RomLibrary {
    private static final int KIB = 1024;
    private static final String DIRECTORY = DocumentsContract.Document.MIME_TYPE_DIR;

    private enum Model {
        MK2("SC-55mkII", false, "rom1.bin", "rom2.bin", "waverom1.bin", "waverom2.bin", "rom_sm.bin"),
        MK1("SC-55", true, "sc55_rom1.bin", "sc55_rom2.bin", "sc55_waverom1.bin",
                "sc55_waverom2.bin", "sc55_waverom3.bin"),
        ST("SC-55ST", false, "rom1.bin", "rom2_st.bin", "waverom1.bin", "waverom2.bin", "rom_sm.bin"),
        SC155("SC-155", true, "sc155_rom1.bin", "sc155_rom2.bin", "sc155_waverom1.bin",
                "sc155_waverom2.bin", "sc155_waverom3.bin");

        final String label;
        final String[] names;
        final int[] sizes;

        Model(String label, boolean mk1, String... names) {
            this.label = label;
            this.names = names;
            sizes = mk1 ? new int[] {32, 256, 1024, 1024, 1024}
                    : new int[] {32, 512, 2048, 1024, 4};
        }
    }

    static final class Revision {
        final String id;
        final String label;
        final int model;
        final String[] filenames;
        final AssetManager assets;

        Revision(String id, String label, Model model, File directory, AssetManager assets) {
            this.id = id;
            this.label = label;
            this.model = model.ordinal();
            this.assets = assets;
            filenames = new String[model.names.length];
            for (int i = 0; i < filenames.length; i++) {
                filenames[i] = new File(directory, model.names[i]).getAbsolutePath();
            }
        }
    }

    private static final class Document {
        final Uri uri;
        final String name;
        final String type;
        final long size;

        Document(Uri uri, String name, String type, long size) {
            this.uri = uri;
            this.name = name;
            this.type = type;
            this.size = size;
        }
    }

    private final ContentResolver resolver;
    private final SharedPreferences preferences;
    private final AssetManager assets;
    private final File cache;

    RomLibrary(Context context) {
        resolver = context.getContentResolver();
        preferences = context.getSharedPreferences("sc55-roms", Context.MODE_PRIVATE);
        assets = context.getAssets();
        cache = new File(context.getFilesDir(), "rom-library");
    }

    List<Revision> revisions() {
        List<Revision> result = new ArrayList<>();
        try {
            JSONArray catalog = new JSONArray(preferences.getString("catalog", "[]"));
            for (int i = 0; i < catalog.length(); i++) {
                Revision revision = decode(catalog.getJSONObject(i));
                if (revision != null) result.add(revision);
            }
        } catch (JSONException | IllegalArgumentException ignored) {
            // An unreadable catalog can be rebuilt by choosing the folder again.
        }
        return result;
    }

    Revision active() {
        String active = preferences.getString("active", null);
        if (active == null) return null;
        try {
            return decode(new JSONObject(active));
        } catch (JSONException | IllegalArgumentException ignored) {
            return null;
        }
    }

    void select(Revision revision) {
        preferences.edit().putString("active", encode(revision).toString()).apply();
    }

    void saveCatalog(List<Revision> revisions) {
        JSONArray catalog = new JSONArray();
        for (Revision revision : revisions) catalog.put(encode(revision));
        preferences.edit().putString("catalog", catalog.toString()).apply();
    }

    private static JSONObject encode(Revision revision) {
        try {
            return new JSONObject().put("id", revision.id).put("label", revision.label)
                    .put("model", Model.values()[revision.model].name());
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private Revision decode(JSONObject json) throws JSONException {
        String id = json.getString("id");
        if (!id.matches("[0-9a-f]{64}")) return null;
        Model model = Model.valueOf(json.getString("model"));
        File directory = new File(cache, id);
        for (String name : model.names) if (!new File(directory, name).isFile()) return null;
        return new Revision(id, json.getString("label"), model, directory, assets);
    }

    List<Revision> importFolder(Uri folder) throws IOException {
        if (!cache.isDirectory() && !cache.mkdirs() && !cache.isDirectory()) {
            throw new IOException("Could not create ROM storage");
        }
        List<Revision> result = new ArrayList<>();
        String rootId = DocumentsContract.getTreeDocumentId(folder);
        List<Document> root = children(folder, rootId);
        scanDirectory(root, "", result);
        for (Document entry : root) {
            if (DIRECTORY.equals(entry.type)) {
                scanDirectory(children(folder, DocumentsContract.getDocumentId(entry.uri)), entry.name, result);
            }
        }
        if (result.isEmpty()) throw new IOException("No complete SC-55 ROM sets found. Unpack ROM archives first.");
        Collections.sort(result, (first, second) -> first.label.compareTo(second.label));
        return result;
    }

    private List<Document> children(Uri tree, String parent) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE};
        List<Document> result = new ArrayList<>();
        try (Cursor cursor = resolver.query(children, columns, null, null, null)) {
            if (cursor == null) throw new IOException("Could not read the ROM folder");
            while (cursor.moveToNext()) {
                checkInterrupted();
                result.add(new Document(DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)),
                        cursor.getString(1), cursor.getString(2), cursor.isNull(3) ? -1 : cursor.getLong(3)));
            }
        }
        return result;
    }

    private void scanDirectory(List<Document> documents, String folder, List<Revision> revisions)
            throws IOException {
        Map<String, Document> files = new HashMap<>();
        for (Document document : documents) {
            if (!DIRECTORY.equals(document.type) && document.name != null) {
                files.put(document.name.toLowerCase(Locale.ROOT), document);
            }
        }
        for (Model model : Model.values()) {
            checkInterrupted();
            boolean complete = true;
            for (int i = 0; i < model.names.length; i++) {
                Document document = files.get(model.names[i]);
                if (document == null || (document.size >= 0 && document.size != model.sizes[i] * KIB)) {
                    complete = false;
                    break;
                }
            }
            if (!complete) continue;
            try {
                Revision revision = importSet(model, files, folder);
                boolean duplicate = false;
                for (Revision existing : revisions) duplicate |= existing.id.equals(revision.id);
                if (!duplicate) revisions.add(revision);
            } catch (IOException ignored) {
                checkInterrupted();
                // An unreadable set does not prevent importing another complete set.
            }
        }
    }

    private Revision importSet(Model model, Map<String, Document> files, String label) throws IOException {
        File temporary = File.createTempFile("scan-", ".tmp", cache);
        if (!temporary.delete() || !temporary.mkdir()) throw new IOException("Could not stage ROM set");
        try {
            MessageDigest digest = sha256();
            digest.update((byte) model.ordinal());
            for (int i = 0; i < model.names.length; i++) {
                String name = model.names[i];
                readRom(files.get(name).uri, new File(temporary, name), model.sizes[i] * KIB, digest);
            }
            StringBuilder id = new StringBuilder(64);
            for (byte value : digest.digest()) id.append(String.format(Locale.ROOT, "%02x", value & 255));
            File stored = new File(cache, id.toString());
            if (!stored.isDirectory()) {
                try {
                    Os.rename(temporary.getAbsolutePath(), stored.getAbsolutePath());
                } catch (ErrnoException error) {
                    if (!stored.isDirectory()) throw new IOException("Could not store ROM set", error);
                }
            }
            String revisionLabel = label.isEmpty() ? model.label : model.label + " · " + label;
            return new Revision(id.toString(), revisionLabel, model, stored, assets);
        } finally {
            File[] filesToRemove = temporary.listFiles();
            if (filesToRemove != null) for (File file : filesToRemove) file.delete();
            temporary.delete();
        }
    }

    private void readRom(Uri uri, File file, int size, MessageDigest digest) throws IOException {
        try (InputStream input = resolver.openInputStream(uri);
             FileOutputStream output = new FileOutputStream(file)) {
            if (input == null) throw new IOException("Could not read a ROM");
            byte[] buffer = new byte[8192];
            int remaining = size;
            while (remaining > 0) {
                checkInterrupted();
                int read = input.read(buffer, 0, Math.min(remaining, buffer.length));
                if (read < 0) throw new IOException("Invalid ROM size");
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
                remaining -= read;
            }
            if (input.read() != -1) throw new IOException("Invalid ROM size");
        }
    }

    private static void checkInterrupted() throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new IOException("Folder scan cancelled");
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
