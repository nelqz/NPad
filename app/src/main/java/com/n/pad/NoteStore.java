package com.n.pad;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Notes are stored as plain text files in filesDir/notes/&lt;id&gt;.txt
 * Format: line 1 = title, everything after the first newline = body.
 *
 * Only the notes directory is derived from the Context; the Context itself is
 * not retained, so this class can never leak an Activity.
 */
public class NoteStore {

    private final File dir;

    public NoteStore(Context context) {
        dir = new File(context.getFilesDir(), "notes");
        if (!dir.exists()) dir.mkdirs();
    }

    public List<Note> loadAll() {
        List<Note> notes = new ArrayList<Note>();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.getName().endsWith(".txt")) {
                    Note n = read(f);
                    if (n != null) notes.add(n);
                }
            }
        }
        Collections.sort(notes, new Comparator<Note>() {
            @Override
            public int compare(Note a, Note b) {
                return Long.compare(b.modified, a.modified);
            }
        });
        return notes;
    }

    /**
     * Writes the note to a temp file first and then renames it over the real
     * file, so a crash or write failure mid-save can never truncate the
     * original note. Returns true only if the note is safely on disk.
     */
    public boolean save(Note note) {
        if (note.id == 0) {
            // currentTimeMillis can repeat (fast successive saves) or move
            // backwards (clock change); skip ids that are already taken so a
            // new note can never overwrite an existing one.
            note.id = System.currentTimeMillis();
            while (fileFor(note.id).exists()) note.id++;
        }
        note.modified = System.currentTimeMillis();
        File target = fileFor(note.id);
        File tmp = new File(dir, note.id + ".tmp");
        String title = note.title == null ? "" : note.title.replace('\n', ' ').replace('\r', ' ');
        try (OutputStreamWriter w = new OutputStreamWriter(
                new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            w.write(title);
            w.write("\n");
            w.write(note.body == null ? "" : note.body);
        } catch (IOException e) {
            tmp.delete();
            return false;
        }
        if (!tmp.renameTo(target)) {
            // renameTo over an existing file fails on some filesystems;
            // fall back to replace-then-rename (tmp still holds the new data).
            if (target.exists()) target.delete();
            if (!tmp.renameTo(target)) {
                tmp.delete();
                return false;
            }
        }
        target.setLastModified(note.modified);
        return true;
    }

    public void delete(Note note) {
        if (note != null && note.id != 0) {
            fileFor(note.id).delete();
        }
    }

    private File fileFor(long id) {
        return new File(dir, id + ".txt");
    }

    private Note read(File f) {
        String name = f.getName();
        long id;
        try {
            id = Long.parseLong(name.substring(0, name.length() - ".txt".length()));
        } catch (NumberFormatException e) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        // Must match the writer's explicit UTF-8; FileReader would use the
        // platform default charset (UTF-8 on Android today, but not guaranteed).
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) != -1) sb.append(buf, 0, n);
        } catch (IOException e) {
            return null;
        }
        String content = sb.toString();
        String title = "";
        String body = "";
        int nl = content.indexOf('\n');
        if (nl >= 0) {
            title = content.substring(0, nl);
            body = content.substring(nl + 1);
        } else {
            title = content;
        }
        return new Note(id, title, body, f.lastModified());
    }
}
