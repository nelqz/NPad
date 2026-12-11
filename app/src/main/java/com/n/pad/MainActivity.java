package com.n.pad;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private NoteStore store;

    // List screen
    private View listScreen;
    private ListView notesList;
    private View emptyView;
    private TextView countTv;
    private TextView emptyTitleTv;
    private TextView emptyBodyTv;
    private EditText searchEt;
    private ImageButton clearSearchBtn;

    // Editor screen
    private View editorScreen;
    private TextView editorHeadingTv;
    private ImageButton deleteBtn;
    private EditText titleEt;
    private EditText bodyEt;
    private TextView wordCountTv;
    private TextView savedTv;

    // Custom delete dialog
    private View dialogOverlay;
    private TextView dialogMessageTv;

    private final List<Note> allNotes = new ArrayList<Note>();
    private final List<Note> shownNotes = new ArrayList<Note>();
    private NoteAdapter adapter;

    private Note currentNote;      // note being edited, null = new unsaved note
    private Note pendingDelete;    // note awaiting delete confirmation
    private boolean inEditor;
    private boolean editorDirty;   // true when editor text differs from what's on disk
    private boolean applyingText;  // guards watchers while we set text programmatically
    private LayoutInflater inflater;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);
        store = new NoteStore(this);
        inflater = LayoutInflater.from(this);

        listScreen = findViewById(R.id.listScreen);
        notesList = (ListView) findViewById(R.id.notesList);
        emptyView = findViewById(R.id.emptyView);
        countTv = (TextView) findViewById(R.id.countTv);
        emptyTitleTv = (TextView) findViewById(R.id.emptyTitleTv);
        emptyBodyTv = (TextView) findViewById(R.id.emptyBodyTv);
        searchEt = (EditText) findViewById(R.id.searchEt);
        clearSearchBtn = (ImageButton) findViewById(R.id.clearSearchBtn);

        editorScreen = findViewById(R.id.editorScreen);
        editorHeadingTv = (TextView) findViewById(R.id.editorHeadingTv);
        deleteBtn = (ImageButton) findViewById(R.id.deleteBtn);
        titleEt = (EditText) findViewById(R.id.titleEt);
        bodyEt = (EditText) findViewById(R.id.bodyEt);
        wordCountTv = (TextView) findViewById(R.id.wordCountTv);
        savedTv = (TextView) findViewById(R.id.savedTv);

        dialogOverlay = findViewById(R.id.dialogOverlay);
        dialogMessageTv = (TextView) findViewById(R.id.dialogMessageTv);

        adapter = new NoteAdapter();
        notesList.setAdapter(adapter);

        notesList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                openEditor(shownNotes.get(position));
            }
        });
        notesList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                showDeleteDialog(shownNotes.get(position));
                return true;
            }
        });

        ((ImageButton) findViewById(R.id.fabNew)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEditor(null);
            }
        });

        clearSearchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchEt.setText("");
            }
        });

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                clearSearchBtn.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                applyFilter();
            }
        });

        searchEt.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard();
                    return true;
                }
                return false;
            }
        });

        ((ImageButton) findViewById(R.id.backBtn)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                leaveEditor();
            }
        });

        ((ImageButton) findViewById(R.id.saveBtn)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // leaveEditor() saves (once, and only if dirty) before leaving.
                leaveEditor();
            }
        });

        deleteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentNote != null) showDeleteDialog(currentNote);
            }
        });

        TextWatcher editorWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (applyingText) return;
                editorDirty = true;
                savedTv.setText("Unsaved changes");
                updateWordCount();
            }
        };
        titleEt.addTextChangedListener(editorWatcher);
        bodyEt.addTextChangedListener(editorWatcher);

        dialogOverlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideDeleteDialog();
            }
        });
        findViewById(R.id.dialogCard).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Swallow clicks so the card itself doesn't dismiss the dialog.
            }
        });
        findViewById(R.id.dialogCancelBtn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideDeleteDialog();
            }
        });
        findViewById(R.id.dialogConfirmBtn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete();
            }
        });

        refreshFromDisk();
    }

    // ------------------------------------------------------------ list

    private void refreshFromDisk() {
        allNotes.clear();
        allNotes.addAll(store.loadAll());
        applyFilter();
    }

    private void applyFilter() {
        String q = searchEt.getText().toString().trim().toLowerCase(Locale.getDefault());
        shownNotes.clear();
        for (Note n : allNotes) {
            if (q.isEmpty()
                    || n.title.toLowerCase(Locale.getDefault()).contains(q)
                    || n.body.toLowerCase(Locale.getDefault()).contains(q)) {
                shownNotes.add(n);
            }
        }
        adapter.notifyDataSetChanged();

        int count = allNotes.size();
        countTv.setText(count == 0 ? "No notes"
                : count == 1 ? "1 note" : count + " notes");

        if (shownNotes.isEmpty()) {
            notesList.setVisibility(View.GONE);
            emptyView.setVisibility(View.VISIBLE);
            if (q.isEmpty()) {
                emptyTitleTv.setText(R.string.empty_title);
                emptyBodyTv.setText(R.string.empty_body);
            } else {
                emptyTitleTv.setText(R.string.no_results_title);
                emptyBodyTv.setText(R.string.no_results_body);
            }
        } else {
            notesList.setVisibility(View.VISIBLE);
            emptyView.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------ editor

    private void openEditor(Note note) {
        currentNote = note;
        inEditor = true;
        applyingText = true;
        titleEt.setText(note == null ? "" : note.title);
        bodyEt.setText(note == null ? "" : note.body);
        applyingText = false;
        editorDirty = false;
        pendingDelete = null;

        editorHeadingTv.setText(note == null ? R.string.new_note : R.string.edit_note);
        deleteBtn.setVisibility(note == null ? View.GONE : View.VISIBLE);
        savedTv.setText("");
        updateWordCount();

        listScreen.setVisibility(View.GONE);
        editorScreen.setVisibility(View.VISIBLE);
        dialogOverlay.setVisibility(View.GONE);

        // Focus the body for a new note, the title for an existing one.
        EditText focus = note == null ? bodyEt : titleEt;
        focus.requestFocus();
        focus.setSelection(focus.getText().length());
        showKeyboard(focus);
    }

    private void leaveEditor() {
        saveCurrent();
        inEditor = false;
        currentNote = null;
        hideKeyboard();
        editorScreen.setVisibility(View.GONE);
        listScreen.setVisibility(View.VISIBLE);
        refreshFromDisk();
    }

    /**
     * Saves the editor content, but only when it actually changed — opening a
     * note and backing out untouched must not rewrite the file or bump its
     * modified time (which would falsely re-sort it to the top of the list).
     * A brand-new blank note is discarded; an existing note the user cleared
     * is saved empty rather than silently deleted (deletion needs the trash
     * button / long-press confirmation). Returns true if safely on disk.
     */
    private boolean saveCurrent() {
        if (!inEditor || !editorDirty) return true;
        String title = titleEt.getText().toString().trim();
        String body = bodyEt.getText().toString();
        if (title.isEmpty() && body.trim().isEmpty() && currentNote == null) {
            editorDirty = false;
            return true;
        }
        if (currentNote == null) currentNote = new Note();
        currentNote.title = title;
        currentNote.body = body;
        boolean ok = store.save(currentNote);
        if (ok) {
            editorDirty = false;
            savedTv.setText("Saved " + new SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(new Date(currentNote.modified)));
        } else {
            // Don't claim success the disk didn't deliver; stays dirty so the
            // next pause/back retries instead of dropping the edits.
            savedTv.setText("Couldn't save");
        }
        return ok;
    }

    private void updateWordCount() {
        // Count in place instead of split("\\s+"), which allocates an array
        // of every word on every keystroke.
        String text = bodyEt.getText().toString();
        int words = 0;
        boolean inWord = false;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                inWord = false;
            } else if (!inWord) {
                inWord = true;
                words++;
            }
        }
        int chars = text.length();
        wordCountTv.setText(words + (words == 1 ? " word" : " words")
                + " · " + chars + (chars == 1 ? " char" : " chars"));
    }

    // ------------------------------------------------------------ custom delete dialog

    private void showDeleteDialog(Note note) {
        pendingDelete = note;
        dialogMessageTv.setText("“" + note.displayTitle() + "”\n"
                + getString(R.string.delete_message));
        dialogOverlay.setVisibility(View.VISIBLE);
    }

    private void hideDeleteDialog() {
        pendingDelete = null;
        dialogOverlay.setVisibility(View.GONE);
    }

    private void confirmDelete() {
        Note victim = pendingDelete;
        hideDeleteDialog();
        if (victim == null) return;
        store.delete(victim);
        // Compare by id, not reference: after a configuration-change restore
        // currentNote and pendingDelete are re-bound to fresh instances.
        if (inEditor && currentNote != null && victim.id != 0 && currentNote.id == victim.id) {
            // Deleted from inside the editor: drop it without re-saving.
            inEditor = false;
            currentNote = null;
            hideKeyboard();
            editorScreen.setVisibility(View.GONE);
            listScreen.setVisibility(View.VISIBLE);
        }
        refreshFromDisk();
    }

    // ------------------------------------------------------------ lifecycle / back

    @Override
    public void onBackPressed() {
        if (dialogOverlay.getVisibility() == View.VISIBLE) {
            hideDeleteDialog();
        } else if (inEditor) {
            leaveEditor();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Autosave when the app backgrounds. Skip while changing
        // configurations (rotation): the EditTexts carry their text into the
        // new instance via saved-instance-state, and saving here would write
        // the draft under an id the new instance doesn't know about,
        // producing a duplicate note on the next save.
        if (inEditor && !isChangingConfigurations()) saveCurrent();
    }

    /**
     * The framework already saves/restores the EditTexts' text (they have ids),
     * but our own editor/dialog state must be carried across rotation and
     * process death explicitly — otherwise the user lands back on the list
     * with their draft hidden in invisible editor fields.
     */
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("inEditor", inEditor);
        outState.putLong("currentId", currentNote != null ? currentNote.id : 0);
        outState.putLong("pendingId", pendingDelete != null ? pendingDelete.id : 0);
    }

    @Override
    protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state); // restores EditText text first
        if (state == null || !state.getBoolean("inEditor")) return;
        long currentId = state.getLong("currentId", 0);
        currentNote = currentId != 0 ? findNoteById(currentId) : null;
        inEditor = true;
        editorHeadingTv.setText(currentNote == null ? R.string.new_note : R.string.edit_note);
        deleteBtn.setVisibility(currentNote == null ? View.GONE : View.VISIBLE);
        listScreen.setVisibility(View.GONE);
        editorScreen.setVisibility(View.VISIBLE);
        // Dirty iff the restored text differs from the stored note (rotation
        // deliberately skipped the onPause autosave, above).
        String title = titleEt.getText().toString().trim();
        String body = bodyEt.getText().toString();
        editorDirty = currentNote == null
                ? (!title.isEmpty() || !body.trim().isEmpty())
                : !title.equals(currentNote.title.trim()) || !body.equals(currentNote.body);
        savedTv.setText(editorDirty ? "Unsaved changes" : "");
        updateWordCount();
        long pendingId = state.getLong("pendingId", 0);
        if (pendingId != 0) {
            Note pending = findNoteById(pendingId);
            if (pending != null) showDeleteDialog(pending);
        }
    }

    private Note findNoteById(long id) {
        for (Note n : allNotes) {
            if (n.id == id) return n;
        }
        return null;
    }

    // ------------------------------------------------------------ helpers

    private void showKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard() {
        View v = getCurrentFocus();
        if (v != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    static String formatDate(long millis) {
        if (millis <= 0) return "";
        Date then = new Date(millis);
        Date now = new Date();
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.getDefault());
        if (day.format(then).equals(day.format(now))) {
            return "Today " + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(then);
        }
        return new SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()).format(then);
    }

    // ------------------------------------------------------------ adapter

    private class NoteAdapter extends BaseAdapter {

        @Override public int getCount() { return shownNotes.size(); }
        @Override public Note getItem(int position) { return shownNotes.get(position); }
        @Override public long getItemId(int position) { return shownNotes.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder h;
            if (convertView == null) {
                convertView = inflater.inflate(R.layout.item_note, parent, false);
                h = new ViewHolder();
                h.title = (TextView) convertView.findViewById(R.id.noteTitleTv);
                h.preview = (TextView) convertView.findViewById(R.id.notePreviewTv);
                h.date = (TextView) convertView.findViewById(R.id.noteDateTv);
                convertView.setTag(h);
            } else {
                h = (ViewHolder) convertView.getTag();
            }
            Note n = shownNotes.get(position);
            h.title.setText(n.displayTitle());
            h.preview.setText(n.preview());
            h.date.setText(formatDate(n.modified));
            return convertView;
        }
    }

    private static class ViewHolder {
        TextView title;
        TextView preview;
        TextView date;
    }
}
