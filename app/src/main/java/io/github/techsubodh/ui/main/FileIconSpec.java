package io.github.techsubodh.ui.main;

import com.honey.product.R;
import io.github.techsubodh.feature.apk.ApkIconHelper;
import io.github.techsubodh.ui.common.theme.ThemeRegistry;
import io.github.techsubodh.util.io.FileUtils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.LruCache;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import org.apache.commons.io.FilenameUtils;
import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Shared file-type artwork for pane rows and configurable bookmark shortcuts.
 *
 * <p>An active theme pack may replace any icon with a bounded PNG served from
 * its own process (or a host-side local snapshot). Pack icons win over built-in
 * artwork. Core file kinds use MT-style tiles; the 3D preference controls other
 * built-in artwork.
 */
public record FileIconSpec(int glyph, int background, int foreground, int label) {
    public static final FileIconSpec FOLDER = new FileIconSpec(R.drawable.mt_file_folder, 0xFF1B1B1B, Color.WHITE, R.string.folder);
    public static final FileIconSpec APK = spec(R.drawable.apk_document_24px, 0xFF2E7D32, R.string.shortcut_icon_apk);
    public static final FileIconSpec IMAGE = spec(R.drawable.image_24px, 0xFF6A1B9A, R.string.image);
    public static final FileIconSpec VIDEO = spec(R.drawable.video_24px, 0xFFC62828, R.string.shortcut_icon_video);
    public static final FileIconSpec RIVE = spec(R.drawable.ic_rive_24, 0xFFE64A19, R.string.shortcut_icon_rive);
    public static final FileIconSpec AUDIO = spec(R.drawable.music_24px, 0xFFC44C4C, R.string.shortcut_icon_audio);
    public static final FileIconSpec ARSC = spec(R.drawable.mt_file_arsc, 0xFFDAA138, R.string.shortcut_icon_resources);
    public static final FileIconSpec DEX = spec(R.drawable.mt_file_dex, 0xFF269A8E, R.string.shortcut_icon_dex);
    public static final FileIconSpec ARCHIVE = spec(R.drawable.baseline_folder_zip_24, 0xFFE65100, R.string.shortcut_icon_archive);
    public static final FileIconSpec STICKER = spec(R.drawable.ic_sticker_24px, 0xFF00897B, R.string.shortcut_icon_sticker);
    public static final FileIconSpec PDF = spec(R.drawable.ic_file_pdf, 0xFFB83B3B, R.string.shortcut_icon_pdf);
    public static final FileIconSpec ZIP = spec(R.drawable.ic_file_zip, 0xFF855843, R.string.shortcut_icon_archive);
    public static final FileIconSpec TEXT = spec(R.drawable.mt_file_text, 0xFF3B6CE2, R.string.shortcut_icon_text);
    public static final FileIconSpec JAVA = spec(R.drawable.ic_file_java, 0xFF5578BC, R.string.shortcut_icon_java);
    public static final FileIconSpec JAR = spec(R.drawable.ic_file_jar, 0xFF8C5A44, R.string.shortcut_icon_archive);
    public static final FileIconSpec KOTLIN = spec(R.drawable.code_24px, 0xFF7F52FF, R.string.shortcut_icon_kotlin);
    public static final FileIconSpec XML = spec(R.drawable.mt_file_xml, 0xFF3B6CE2, R.string.shortcut_icon_xml);
    public static final FileIconSpec HTML = spec(R.drawable.mt_file_html, 0xFF2196F3, R.string.shortcut_icon_xml);
    public static final FileIconSpec JSON = spec(R.drawable.mt_file_text, 0xFF3B6CE2, R.string.shortcut_icon_json);
    public static final FileIconSpec PYTHON = spec(R.drawable.code_24px, 0xFF306998, R.string.shortcut_icon_python);
    public static final FileIconSpec SMALI = spec(R.drawable.code_24px, 0xFF00897B, R.string.shortcut_icon_smali);
    public static final FileIconSpec JS = spec(R.drawable.code_24px, 0xFFF9A825, R.string.shortcut_icon_js);
    public static final FileIconSpec ELF = spec(R.drawable.terminal_24px, 0xFF37474F, R.string.shortcut_icon_elf);
    public static final FileIconSpec DISK = spec(R.drawable.ic_disk_drive_24px, 0xFF455A64, R.string.shortcut_icon_disk);
    public static final FileIconSpec DATABASE = spec(R.drawable.mt_file_db, 0xFF9E5DB5, R.string.shortcut_icon_database);
    public static final FileIconSpec FONT = spec(R.drawable.ic_font_aa_24px, 0xFFD84315, R.string.shortcut_icon_font);
    public static final FileIconSpec BINARY = spec(R.drawable.mt_file_blank, 0xFF607D8B, R.string.shortcut_icon_binary);
    public static final FileIconSpec SO = spec(R.drawable.mt_file_so, 0xFF607D8B, R.string.shortcut_icon_binary);
    public static final FileIconSpec SPLIT_APK = spec(R.drawable.mt_file_apks, 0xFF6D4C41, R.string.shortcut_icon_apk);
    public static final FileIconSpec PROTO = spec(R.drawable.mt_file_blank, 0xFF607D8B, R.string.shortcut_icon_data);
    public static final FileIconSpec DOCUMENT = spec(R.drawable.ic_office_doc_24px, 0xFF1565C0, R.string.shortcut_icon_document);
    public static final FileIconSpec SHEET = spec(R.drawable.ic_office_sheet_24px, 0xFF2E7D32, R.string.shortcut_icon_sheet);
    public static final FileIconSpec SLIDE = spec(R.drawable.ic_office_slide_24px, 0xFFE65100, R.string.shortcut_icon_slide);
    public static final FileIconSpec SCRIPT = spec(R.drawable.terminal_24px, 0xFF283593, R.string.shortcut_icon_script);
    public static final FileIconSpec BACKUP = spec(R.drawable.ic_history, 0xFF5D4037, R.string.shortcut_icon_backup);
    public static final FileIconSpec CERTIFICATE = spec(R.drawable.ic_certificate_seal_24px, 0xFFF57F17, R.string.shortcut_icon_certificate);
    public static final FileIconSpec FILE = spec(R.drawable.mt_file_blank, 0xFF607D8B, R.string.file);

    private static FileIconSpec spec(int glyph, int color, int label) { return new FileIconSpec(glyph, color, Color.WHITE, label); }

    public static List<FileIconSpec> all() {
        return List.of(FOLDER, FILE, APK, SPLIT_APK, IMAGE, VIDEO, RIVE, AUDIO, DEX, ARSC, ARCHIVE, STICKER, PDF, TEXT,
                JAVA, KOTLIN, XML, HTML, JSON, PYTHON, SMALI, JS,
                ELF, DISK, DATABASE, FONT, SO, BINARY, PROTO, DOCUMENT, SHEET, SLIDE, SCRIPT, BACKUP, CERTIFICATE);
    }

    /** Returns the distinct code/markup FileIconSpec for a dotted lowercase extension, or null. */
    public static FileIconSpec codeSpecForExt(String extWithDot) {
        if (extWithDot == null) return null;
        return switch (extWithDot) {
            case ".java" -> JAVA;
            case ".kt", ".kts" -> KOTLIN;
            case ".html", ".htm", ".xhtml" -> HTML;
            case ".xml", ".axml" -> XML;
            case ".json", ".yaml", ".yml", ".toml" -> JSON;
            case ".py", ".pyw" -> PYTHON;
            case ".smali" -> SMALI;
            case ".js", ".mjs", ".cjs", ".ts", ".mts", ".jsx", ".tsx" -> JS;
            default -> null;
        };
    }

    public static FileIconSpec forPath(String path, boolean directory) {
        return forPath(path, directory, 0);
    }

    public static FileIconSpec forPath(String path, boolean directory, int theme) {
        if (directory) return FOLDER;
        String extension = "." + FilenameUtils.getExtension(path).toLowerCase(Locale.ROOT);
        if (extension.equals(".jar")) return JAR;
        if (ApkIconHelper.isApkLikeExt(extension))
            return List.of(".apks", ".xapk", ".apkm", ".aspk").contains(extension) ? SPLIT_APK : APK;
        if (extension.equals(".zip")) return ZIP;
        if (FileUtils.matchExt(extension, FileUtils.IMAGE_EXTS)) return IMAGE;
        if (FileUtils.matchExt(extension, FileUtils.VIDEO_EXTS)) return VIDEO;
        if (".riv".equals(extension)) return RIVE;
        if (FileUtils.matchExt(extension, FileUtils.AUDIO_EXTS)) return AUDIO;
        if (FileUtils.matchExt(extension, FileUtils.ARCHIVE_EXTS)) return ARCHIVE;
        if (extension.equals(".pdf")) return PDF;
        if (extension.equals(".dex") || extension.equals(".mtcr") || extension.equals(".dexdiff")) return DEX;
        if (extension.equals(".arsc")) return ARSC;
        FileIconSpec codeSpec = codeSpecForExt(extension);
        if (codeSpec != null) return codeSpec;
        if (".properties".equals(extension)) return TEXT;
        if (isDbSidecarExt(extension)) return FILE;
        if (isDatabaseExt(extension)) return DATABASE;
        if (isFontExt(extension)) return FONT;
        if (".so".equals(extension)) return SO;
        if (isBinaryExt(extension)) return BINARY;
        if (isProtoExt(extension)) return PROTO;
        if (isWordExt(extension)) return DOCUMENT;
        if (isSheetExt(extension)) return SHEET;
        if (isSlideExt(extension)) return SLIDE;
        if (isScriptExt(extension)) return SCRIPT;
        if (isBackupExt(extension)) return BACKUP;
        if (isCertExt(extension)) return CERTIFICATE;
        if (FileUtils.matchExt(extension, FileUtils.TEXT_EXTS)) return TEXT;
        if (List.of(".img", ".iso", ".vdi", ".vhd", ".vhdx", ".vmdk", ".qcow2", ".ext4", ".wad", ".payload").contains(extension)
                || "payload.bin".equalsIgnoreCase(FilenameUtils.getName(path))) return DISK;
        if (FileUtils.isElf(path)) return ELF;
        return FILE;
    }

    static boolean isDbSidecarExt(String ext) {
        return ".db-shm".equals(ext) || ".db-wal".equals(ext) || ".db-journal".equals(ext)
                || ".workdb-wal".equals(ext) || ".workdb-shm".equals(ext);
    }

    static boolean isDatabaseExt(String ext) {
        return ".db".equals(ext) || ".sqlite".equals(ext) || ".sqlite3".equals(ext)
                || ".workdb".equals(ext) || ".ldb".equals(ext) || ".dbf".equals(ext)
                || ".mdb".equals(ext) || ".accdb".equals(ext) || ".rdb".equals(ext)
                || ".realm".equals(ext) || ".kdbx".equals(ext) || ".wallet".equals(ext)
                || ".keychain".equals(ext);
    }

    static int standardTileDrawable(FileIconSpec spec) {
        if (spec == FOLDER) return R.drawable.mt_file_folder;
        if (spec == JAVA) return R.drawable.ic_file_java;
        if (spec == JAR) return R.drawable.ic_file_jar;
        if (spec == AUDIO) return R.drawable.ic_audio_file;
        if (spec == PDF) return R.drawable.ic_file_pdf;
        if (spec == ZIP) return R.drawable.ic_file_zip;
        if (spec == XML) return R.drawable.mt_file_xml;
        if (spec == HTML) return R.drawable.mt_file_html;
        if (spec == DATABASE) return R.drawable.mt_file_db;
        if (spec == DEX) return R.drawable.mt_file_dex;
        if (spec == ARSC) return R.drawable.mt_file_arsc;
        if (spec == SO) return R.drawable.mt_file_so;
        if (spec == SPLIT_APK) return R.drawable.mt_file_apks;
        if (spec == TEXT || spec == JSON) return R.drawable.mt_file_text;
        if (spec == BINARY || spec == PROTO || spec == FILE) return R.drawable.mt_file_blank;
        return 0;
    }

    static boolean isFontExt(String ext) {
        return ".ttf".equals(ext) || ".otf".equals(ext) || ".woff".equals(ext) || ".woff2".equals(ext) || ".ttc".equals(ext);
    }

    static boolean isBinaryExt(String ext) {
        return ".so".equals(ext) || ".bin".equals(ext) || ".dat".equals(ext) || ".vdex".equals(ext)
                || ".odex".equals(ext) || ".art".equals(ext) || ".o".equals(ext) || ".dylib".equals(ext) || ".dll".equals(ext)
                || ".binproto".equals(ext) || ".binwalk".equals(ext) || ".bios".equals(ext) || ".rom".equals(ext)
                || ".dtbo".equals(ext) || ".vbmeta".equals(ext) || ".sparse".equals(ext) || ".chd".equals(ext)
                || ".cso".equals(ext) || ".pbp".equals(ext) || ".gb".equals(ext) || ".gba".equals(ext)
                || ".gbc".equals(ext) || ".nds".equals(ext) || ".nes".equals(ext) || ".n64".equals(ext)
                || ".z64".equals(ext) || ".sfc".equals(ext) || ".smc".equals(ext) || ".oat".equals(ext)
                || ".pyc".equals(ext) || ".wasm".equals(ext) || ".tflite".equals(ext) || ".onnx".equals(ext)
                || ".h5".equals(ext) || ".mat".equals(ext) || ".msgpack".equals(ext) || ".pcap".equals(ext)
                || ".pcapng".equals(ext) || ".cap".equals(ext) || ".snoop".equals(ext) || ".trace".equals(ext)
                || ".hprof".equals(ext) || ".shm".equals(ext) || ".wal".equals(ext) || ".seed".equals(ext)
                || ".xpo".equals(ext) || ".crypt14".equals(ext) || ".crypt15".equals(ext);
    }

    static boolean isProtoExt(String ext) {
        return ".pb".equals(ext) || ".proto".equals(ext) || ".preferences_pb".equals(ext) || ".pma".equals(ext) || ".bson".equals(ext)
                || ".parquet".equals(ext) || ".arrow".equals(ext) || ".avro".equals(ext);
    }

    static boolean isWordExt(String ext) {
        return ".doc".equals(ext) || ".docx".equals(ext) || ".odt".equals(ext) || ".rtf".equals(ext)
                || ".fb2".equals(ext) || ".mobi".equals(ext) || ".azw3".equals(ext);
    }

    static boolean isSheetExt(String ext) {
        return ".xls".equals(ext) || ".xlsx".equals(ext) || ".csv".equals(ext) || ".ods".equals(ext) || ".tsv".equals(ext);
    }

    static boolean isSlideExt(String ext) {
        return ".ppt".equals(ext) || ".pptx".equals(ext) || ".odp".equals(ext);
    }

    static boolean isScriptExt(String ext) {
        return ".sh".equals(ext) || ".bash".equals(ext) || ".py".equals(ext) || ".c".equals(ext)
                || ".cpp".equals(ext) || ".h".equals(ext) || ".hpp".equals(ext) || ".cs".equals(ext)
                || ".rs".equals(ext) || ".go".equals(ext) || ".lua".equals(ext);
    }

    static boolean isBackupExt(String ext) {
        return ".bak".equals(ext) || ".backup".equals(ext) || ".old".equals(ext) || ".orig".equals(ext) || ".save".equals(ext);
    }

    static boolean isCertExt(String ext) {
        return ".pem".equals(ext) || ".crt".equals(ext) || ".cer".equals(ext) || ".key".equals(ext)
                || ".keystore".equals(ext) || ".jks".equals(ext) || ".bks".equals(ext) || ".der".equals(ext) || ".p12".equals(ext) || ".pfx".equals(ext)
                || ".asc".equals(ext) || ".gpg".equals(ext) || ".csr".equals(ext) || ".crl".equals(ext)
                || ".sig".equals(ext) || ".idsig".equals(ext) || ".pub".equals(ext) || ".p8".equals(ext) || ".pk8".equals(ext);
    }

    /** Semantic key used by theme packs to override this icon. Every
     *  {@link #all()} entry resolves to a distinct
     *  {@link ThemePackContracts#ICON_KINDS} key; only FILE intentionally
     *  doubles as the generic fallback. */
    public String iconKey() {
        if (this == FOLDER) return "folder";
        if (this == APK) return "apk";
        if (this == IMAGE) return "image";
        if (this == VIDEO) return "video";
        if (this == RIVE) return "rive";
        if (this == AUDIO) return "audio";
        if (this == ZIP) return "archive";
        if (this == ARSC) return "arsc";
        if (this == DEX) return "dex";
        if (this == ARCHIVE) return "archive";
        if (this == JAR) return "archive";
        if (this == STICKER) return "sticker";
        if (this == PDF) return "pdf";
        if (this == TEXT) return "text";
        if (this == JAVA) return "java";
        if (this == KOTLIN) return "kotlin";
        if (this == XML) return "xml";
        if (this == HTML) return "html";
        if (this == JSON) return "json";
        if (this == PYTHON) return "python";
        if (this == SMALI) return "smali";
        if (this == JS) return "js";
        if (this == ELF) return "elf";
        if (this == DISK) return "disk";
        if (this == DATABASE) return "database";
        if (this == FONT) return "font";
        if (this == BINARY) return "binary";
        if (this == PROTO) return "proto";
        if (this == DOCUMENT) return "document";
        if (this == SHEET) return "sheet";
        if (this == SLIDE) return "slide";
        if (this == SCRIPT) return "script";
        if (this == BACKUP) return "backup";
        if (this == CERTIFICATE) return "certificate";
        return "file";
    }

    /** Returns null now that theme packs are removed. */
    public static File packIconFile(Context context, String key) {
        return null;
    }

    /** Returns null now that theme packs are removed. */
    public static Bitmap packBitmap(Context context, String key) {
        return null;
    }

    /** Returns {@code fallback} directly now that theme packs are removed. */
    public static Drawable packOverlay(Context context, String key, Drawable fallback) {
        return fallback;
    }

    /** Convenience overlay for a resource id fallback, resolved with the current theme. */
    public static Drawable packOverlay(Context context, String key, int fallbackRes) {
        return ResourcesCompat.getDrawable(context.getResources(), fallbackRes, context.getTheme());
    }

    /** Drawable for this spec using the built-in 3D/flat rendering. */
    public Drawable drawable(Context context) {
        if (this == JAR) {
            return ResourcesCompat.getDrawable(context.getResources(), R.drawable.ic_file_jar, context.getTheme());
        }
        if (this == ZIP) {
            return ResourcesCompat.getDrawable(context.getResources(), R.drawable.ic_file_zip, context.getTheme());
        }
        int tile = standardTileDrawable(this);
        if (tile != 0) return ResourcesCompat.getDrawable(context.getResources(), tile, context.getTheme());
        return FileIconArt.drawable(context, this);
    }

    /** Parent ("..") row icon using the built-in folder rendering. */
    public static Drawable parentDrawable(Context context) {
        return FOLDER.drawable(context);
    }

    /** Classic flat vector tile drawable used when 3D icons preference is disabled. */
    public Drawable flatDrawable(Context context) {
        int tile = standardTileDrawable(this);
        if (tile != 0) return ResourcesCompat.getDrawable(context.getResources(), tile, context.getTheme());
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable backgroundDrawable = new GradientDrawable();
        backgroundDrawable.setCornerRadius(6 * density);
        backgroundDrawable.setColor(background);
        Drawable raw = ResourcesCompat.getDrawable(context.getResources(), glyph, context.getTheme());
        if (raw == null) return backgroundDrawable;
        Drawable icon = raw.mutate();
        DrawableCompat.setTint(icon, foreground);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{backgroundDrawable, icon});
        int inset = Math.round(6 * density);
        layer.setLayerInset(1, inset, inset, inset, inset);
        return layer;
    }

    private static Drawable legacyFlatTile(Context context, int glyph, int tileColor, int foreground) {
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(6 * density);
        background.setColor(tileColor);
        Drawable icon = ResourcesCompat.getDrawable(
                context.getResources(), glyph, context.getTheme());
        if (icon == null) return background;
        icon = icon.mutate();
        DrawableCompat.setTint(icon, foreground);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{background, icon});
        int inset = Math.round(6 * density);
        layer.setLayerInset(1, inset, inset, inset, inset);
        return layer;
    }

    /** Classic flat parent folder ("..") drawable. */
    public static Drawable flatParentDrawable(Context context) {
        return FOLDER.flatDrawable(context);
    }
}
