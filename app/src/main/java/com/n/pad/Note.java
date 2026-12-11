package com.n.pad;

/** A single note. id == file name (without .txt); 0 means not saved yet. */
public class Note {
    public long id;
    public String title = "";
    public String body = "";
    public long modified = 0;

    public Note() {
        this.id = 0;
    }

    public Note(long id, String title, String body, long modified) {
        this.id = id;
        this.title = title == null ? "" : title;
        this.body = body == null ? "" : body;
        this.modified = modified;
    }

    public boolean isBlank() {
        // Fields are public, so guard against nulls set from outside.
        return (title == null || title.trim().isEmpty())
                && (body == null || body.trim().isEmpty());
    }

    public String displayTitle() {
        String t = title == null ? "" : title.trim();
        if (!t.isEmpty()) return t;
        String first = firstBodyLine();
        return first.isEmpty() ? "Untitled" : first;
    }

    public String preview() {
        String first = firstBodyLine();
        return first.isEmpty() ? "Empty note" : first;
    }

    private String firstBodyLine() {
        if (body == null) return "";
        for (String line : body.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty()) return s;
        }
        return "";
    }
}
