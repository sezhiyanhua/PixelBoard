package com.akshaykadam.pixelboard.extension.keyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import java.util.ArrayDeque;

public final class GboardParagraphUndoRuntime {
    private static final int CONTEXT_LENGTH = 64;
    private static final int MAX_ENTRIES = 16;
    private static final ArrayDeque<Entry> history = new ArrayDeque<>();

    private GboardParagraphUndoRuntime() {
    }

    public static void remember(EditorInfo editor, boolean incognito, CharSequence text,
            int start, int end, int[] range) {
        if (editor == null || incognito
                || (editor.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) {
            return;
        }
        int type = editor.inputType & (InputType.TYPE_MASK_CLASS | InputType.TYPE_MASK_VARIATION);
        if ((type & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT
                || type == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                || type == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                || type == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) {
            return;
        }
        int left = start - range[0];
        int right = end + range[1];
        if (left == right) {
            return;
        }
        history.addLast(new Entry(
                prefix(text, left), suffix(text, right),
                text.subSequence(left, start).toString(), text.subSequence(start, right).toString()));
        if (history.size() > MAX_ENTRIES) {
            history.removeFirst();
        }
    }

    public static boolean hasHistory() {
        return !history.isEmpty();
    }

    public static String[] match(CharSequence text, int start, int end) {
        Entry entry = history.peekLast();
        if (entry == null || text == null || start != end || start < 0 || start > text.length()) {
            return null;
        }
        if (!entry.leftContext.equals(prefix(text, start)) || !entry.rightContext.equals(suffix(text, end))) {
            return null;
        }
        return new String[] {entry.beforeCursor, entry.afterCursor};
    }

    public static void discardLast() {
        history.pollLast();
    }

    public static void clear() {
        history.clear();
    }

    private static String prefix(CharSequence text, int end) {
        return text.subSequence(Math.max(0, end - CONTEXT_LENGTH), end).toString();
    }

    private static String suffix(CharSequence text, int start) {
        return text.subSequence(start, Math.min(text.length(), start + CONTEXT_LENGTH)).toString();
    }

    private static final class Entry {
        final String leftContext;
        final String rightContext;
        final String beforeCursor;
        final String afterCursor;

        Entry(String leftContext, String rightContext, String beforeCursor, String afterCursor) {
            this.leftContext = leftContext;
            this.rightContext = rightContext;
            this.beforeCursor = beforeCursor;
            this.afterCursor = afterCursor;
        }
    }
}
