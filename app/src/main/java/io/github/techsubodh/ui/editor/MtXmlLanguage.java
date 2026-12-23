package io.github.techsubodh.ui.editor;

import android.content.Context;
import android.content.res.Configuration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.StyleReceiver;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.lang.util.BaseAnalyzeManager;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Lightweight, 100% offline MT Manager-style XML / decompiled AXML syntax
 * highlighter matching exact Light and Dark palette colors.
 *
 * <p>Color IDs stay in 500201..500204 (outside ColorPreviewHelper's dynamic
 * range and well below TextStyle's 19-bit limit).</p>
 */
public final class MtXmlLanguage extends EmptyLanguage {

    static final int XML_TAG_COLOR_ID = 500201;
    static final int XML_VALUE_COLOR_ID = 500202;
    static final int XML_COMMENT_COLOR_ID = 500203;
    static final int XML_PUNCT_COLOR_ID = 500204;

    // Light Theme (exact MT Manager palette)
    private static final int LIGHT_BG = 0xFFFFFFFF;
    private static final int LIGHT_GUTTER = 0xFFFAFAFA;
    private static final int LIGHT_LINE_NUM = 0xFF9E9E9E;
    private static final int LIGHT_LINE_NUM_CUR = 0xFF616161;
    private static final int LIGHT_DIVIDER = 0xFFE0E0E0;
    private static final int LIGHT_CURRENT_LINE = 0xFFFFFDE7;
    private static final int LIGHT_TEXT = 0xFF212121;
    private static final int LIGHT_TAG_ATTR = 0xFF7B1FA2;
    private static final int LIGHT_VALUE = 0xFF00796B;
    private static final int LIGHT_COMMENT = 0xFF8E8E8E;
    private static final int LIGHT_PUNCT = 0xFF424242;

    // Balanced Dark Theme
    private static final int DARK_BG = 0xFF1E1E1E;
    private static final int DARK_GUTTER = 0xFF242424;
    private static final int DARK_LINE_NUM = 0xFF8E8E8E;
    private static final int DARK_LINE_NUM_CUR = 0xFFE0E0E0;
    private static final int DARK_DIVIDER = 0xFF424242;
    private static final int DARK_CURRENT_LINE = 0xFF2A2A2A;
    private static final int DARK_TEXT = 0xFFE0E0E0;
    private static final int DARK_TAG_ATTR = 0xFFCE93D8;
    private static final int DARK_VALUE = 0xFF80CBC4;
    private static final int DARK_COMMENT = 0xFF8E8E8E;
    private static final int DARK_PUNCT = 0xFFBDBDBD;

    private final XmlAnalyzeManager analyzeManager;

    public MtXmlLanguage(@NonNull CodeEditor editor) {
        this.analyzeManager = new XmlAnalyzeManager(editor);
    }

    @NonNull
    @Override
    public AnalyzeManager getAnalyzeManager() {
        return analyzeManager;
    }

    @Override
    public void destroy() {
        analyzeManager.destroy();
    }

    public static boolean isDarkMode(@Nullable Context context) {
        if (context == null) return false;
        int mask = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void applyColors(@Nullable EditorColorScheme scheme, boolean dark) {
        if (scheme == null) return;
        scheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, dark ? DARK_BG : LIGHT_BG);
        scheme.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, dark ? DARK_GUTTER : LIGHT_GUTTER);
        scheme.setColor(EditorColorScheme.LINE_NUMBER, dark ? DARK_LINE_NUM : LIGHT_LINE_NUM);
        scheme.setColor(EditorColorScheme.LINE_NUMBER_CURRENT, dark ? DARK_LINE_NUM_CUR : LIGHT_LINE_NUM_CUR);
        scheme.setColor(EditorColorScheme.LINE_DIVIDER, dark ? DARK_DIVIDER : LIGHT_DIVIDER);
        scheme.setColor(EditorColorScheme.CURRENT_LINE, dark ? DARK_CURRENT_LINE : LIGHT_CURRENT_LINE);
        scheme.setColor(EditorColorScheme.TEXT_NORMAL, dark ? DARK_TEXT : LIGHT_TEXT);
        scheme.setColor(EditorColorScheme.SELECTION_HANDLE, 0xFF2196F3);
        scheme.setColor(EditorColorScheme.SELECTION_INSERT, 0xFF2196F3);
        scheme.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, dark ? 0x552196F3 : 0x332196F3);
        scheme.setColor(XML_TAG_COLOR_ID, dark ? DARK_TAG_ATTR : LIGHT_TAG_ATTR);
        scheme.setColor(XML_VALUE_COLOR_ID, dark ? DARK_VALUE : LIGHT_VALUE);
        scheme.setColor(XML_COMMENT_COLOR_ID, dark ? DARK_COMMENT : LIGHT_COMMENT);
        scheme.setColor(XML_PUNCT_COLOR_ID, dark ? DARK_PUNCT : LIGHT_PUNCT);
    }

    static MappedSpans buildSpans(@NonNull Content content) {
        int lineCount = content.getLineCount();
        MappedSpans.Builder builder = new MappedSpans.Builder(Math.max(1, lineCount));

        long tagStyle = TextStyle.makeStyle(XML_TAG_COLOR_ID);
        long valueStyle = TextStyle.makeStyle(XML_VALUE_COLOR_ID);
        long commentStyle = TextStyle.makeStyle(XML_COMMENT_COLOR_ID, 0, false, true, false);
        long punctStyle = TextStyle.makeStyle(XML_PUNCT_COLOR_ID);
        long normalStyle = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);

        boolean inComment = false;
        boolean inTag = false;
        boolean inQuote = false;
        char quoteChar = 0;

        for (int line = 0; line < lineCount; line++) {
            String text = content.getLine(line).toString();
            int len = text.length();
            if (len == 0) {
                builder.add(line, SpanFactory.obtainNoExt(0, inComment ? commentStyle : normalStyle));
                continue;
            }
            int i = 0;
            boolean addedAny = false;
            long lastStyle = -1L;

            while (i < len) {
                long style;
                int next;

                if (inComment) {
                    int end = text.indexOf("-->", i);
                    style = commentStyle;
                    if (end >= 0) {
                        next = end + 3;
                        inComment = false;
                    } else {
                        next = len;
                    }
                } else if (inQuote) {
                    int end = text.indexOf(quoteChar, i);
                    style = valueStyle;
                    if (end >= 0) {
                        next = end + 1;
                        inQuote = false;
                    } else {
                        next = len;
                    }
                } else if (text.startsWith("<!--", i)) {
                    int end = text.indexOf("-->", i + 4);
                    style = commentStyle;
                    if (end >= 0) {
                        next = end + 3;
                    } else {
                        next = len;
                        inComment = true;
                    }
                } else if (!inTag) {
                    int lt = text.indexOf('<', i);
                    if (lt == i) {
                        inTag = true;
                        if (text.startsWith("</", i) || text.startsWith("<?", i)) {
                            next = i + 2;
                        } else {
                            next = i + 1;
                        }
                        style = punctStyle;
                        // Highlight tag name right after < or </
                        if (!addedAny || lastStyle != style) {
                            builder.add(line, SpanFactory.obtainNoExt(i, style));
                            addedAny = true;
                            lastStyle = style;
                        }
                        i = next;
                        int nameStart = i;
                        while (i < len && isXmlNameChar(text.charAt(i))) i++;
                        if (i > nameStart) {
                            builder.add(line, SpanFactory.obtainNoExt(nameStart, tagStyle));
                            lastStyle = tagStyle;
                        }
                        continue;
                    } else if (lt > i) {
                        style = normalStyle;
                        next = lt;
                    } else {
                        style = normalStyle;
                        next = len;
                    }
                } else {
                    char c = text.charAt(i);
                    if (c == '"' || c == '\'') {
                        quoteChar = c;
                        int end = text.indexOf(quoteChar, i + 1);
                        style = valueStyle;
                        if (end >= 0) {
                            next = end + 1;
                        } else {
                            next = len;
                            inQuote = true;
                        }
                    } else if (c == '>') {
                        style = punctStyle;
                        next = i + 1;
                        inTag = false;
                    } else if ((c == '/' || c == '?') && i + 1 < len && text.charAt(i + 1) == '>') {
                        style = punctStyle;
                        next = i + 2;
                        inTag = false;
                    } else if (c == '=') {
                        style = punctStyle;
                        next = i + 1;
                    } else if (Character.isWhitespace(c)) {
                        style = normalStyle;
                        int j = i + 1;
                        while (j < len && Character.isWhitespace(text.charAt(j))) j++;
                        next = j;
                    } else if (isXmlNameChar(c)) {
                        style = tagStyle;
                        int j = i + 1;
                        while (j < len && isXmlNameChar(text.charAt(j))) j++;
                        next = j;
                    } else {
                        style = normalStyle;
                        next = i + 1;
                    }
                }

                if (!addedAny || style != lastStyle) {
                    builder.add(line, SpanFactory.obtainNoExt(i, style));
                    addedAny = true;
                    lastStyle = style;
                }
                i = next;
            }
        }
        builder.determine(Math.max(0, lineCount - 1));
        return builder.build();
    }

    private static boolean isXmlNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == ':' || c == '_' || c == '-' || c == '.';
    }

    private static final class XmlAnalyzeManager extends BaseAnalyzeManager {

        private final CodeEditor editor;

        XmlAnalyzeManager(CodeEditor editor) {
            this.editor = editor;
        }

        @Override
        public void insert(@NonNull CharPosition start, @NonNull CharPosition end,
                           @NonNull CharSequence insertedContent) {
            analyze();
        }

        @Override
        public void delete(@NonNull CharPosition start, @NonNull CharPosition end,
                           @NonNull CharSequence deletedContent) {
            analyze();
        }

        @Override
        public void rerun() {
            analyze();
        }

        private void analyze() {
            StyleReceiver receiver = getReceiver();
            ContentReference ref = getContentRef();
            if (receiver == null || ref == null) return;
            Content content = ref.getReference();
            if (content == null) return;
            EditorColorScheme scheme = editor == null ? null : editor.getColorScheme();
            if (scheme != null && editor != null) {
                applyColors(scheme, isDarkMode(editor.getContext()));
            }
            receiver.setStyles(this, new Styles(buildSpans(content)));
        }
    }
}
