package io.github.techsubodh.util.text;

/**
 * Unix permission formatting for file rows. Pure helpers over the numeric
 * st_mode (from {@code Os.lstat} on locally stat-able paths), the {@code ls -l}
 * permission column cached on root/Shizuku listings, or the octal output of
 * {@code stat -c %a} (root permission mirror). No android imports so the
 * logic stays unit-testable on the JVM.
 */
public final class FilePermissions {

    /** exec bit per triad: owner, group, other. */
    private static final int[] EXEC_BIT = {0100, 0010, 0001};
    /** setuid / setgid / sticky. */
    private static final int[] SPECIAL_BIT = {04000, 02000, 01000};

    private FilePermissions() {
    }

    /** Display text for a numeric st_mode, e.g. {@code rwxr-x--x (750)}; null when unusable. */
    public static String formatMode(int mode) {
        return formatBits(mode & 07777);
    }

    /** Display text for a {@code stat -c %a} output token ("750", "4755"); null when invalid. */
    public static String formatOctal(String octal) {
        if (octal == null) return null;
        String t = octal.trim();
        if (t.isEmpty() || t.length() > 4) return null;
        int bits = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c < '0' || c > '7') return null;
            bits = (bits << 3) | (c - '0');
        }
        return formatBits(bits);
    }

    /**
     * Display text for the 9-char {@code ls -l} permission column
     * ("rwxr-x--x", "rwSr--r--", ...); null when it is not a valid column.
     * The type character is already stripped by the listings that cache it.
     */
    public static String formatLsMode(String lsMode) {
        if (lsMode == null) return null;
        String s = lsMode.trim();
        if (s.length() != 9) return null;
        int bits = 0;
        for (int t = 0; t < 3; t++) {
            if (s.charAt(t * 3) == 'r') bits |= EXEC_BIT[t] << 2;
            else if (s.charAt(t * 3) != '-') return null;
            if (s.charAt(t * 3 + 1) == 'w') bits |= EXEC_BIT[t] << 1;
            else if (s.charAt(t * 3 + 1) != '-') return null;
            char x = s.charAt(t * 3 + 2);
            if (x == 'x') {
                bits |= EXEC_BIT[t];
            } else if (x == 's' && t < 2) {
                bits |= EXEC_BIT[t] | SPECIAL_BIT[t];
            } else if (x == 'S' && t < 2) {
                bits |= SPECIAL_BIT[t];
            } else if (x == 't' && t == 2) {
                bits |= EXEC_BIT[t] | SPECIAL_BIT[t];
            } else if (x == 'T' && t == 2) {
                bits |= SPECIAL_BIT[t];
            } else if (x != '-') {
                return null;
            }
        }
        return formatBits(bits);
    }

    /** {@code rwxr-x--x (750)} style text from 12 permission bits. */
    private static String formatBits(int bits) {
        StringBuilder sb = new StringBuilder(16);
        for (int t = 0; t < 3; t++) {
            sb.append((bits & (EXEC_BIT[t] << 2)) != 0 ? 'r' : '-');
            sb.append((bits & (EXEC_BIT[t] << 1)) != 0 ? 'w' : '-');
            boolean exec = (bits & EXEC_BIT[t]) != 0;
            boolean special = (bits & SPECIAL_BIT[t]) != 0;
            if (special) {
                sb.append(exec ? (t == 2 ? 't' : 's') : (t == 2 ? 'T' : 'S'));
            } else {
                sb.append(exec ? 'x' : '-');
            }
        }
        sb.append(" (").append(Integer.toOctalString(bits & 07777)).append(')');
        return sb.toString();
    }

    /**
     * Exact 10-character POSIX permission string (e.g. {@code lrwxr-xr-x},
     * {@code -rwxr-xr-x}, {@code -rw-------}, {@code drwxr-xr-x}) with no
     * trailing octal suffix. Pure helper so it stays JVM unit-testable.
     */
    public static String formatPosix10(int mode, boolean isSymlink) {
        char type;
        if (isSymlink) {
            type = 'l';
        } else {
            switch (mode & 0170000) {
                case 0120000: type = 'l'; break;
                case 0040000: type = 'd'; break;
                case 0060000: type = 'b'; break;
                case 0020000: type = 'c'; break;
                case 0010000: type = 'p'; break;
                case 0140000: type = 's'; break;
                default: type = '-'; break;
            }
        }
        int bits = mode & 07777;
        StringBuilder sb = new StringBuilder(10);
        sb.append(type);
        for (int t = 0; t < 3; t++) {
            sb.append((bits & (EXEC_BIT[t] << 2)) != 0 ? 'r' : '-');
            sb.append((bits & (EXEC_BIT[t] << 1)) != 0 ? 'w' : '-');
            boolean exec = (bits & EXEC_BIT[t]) != 0;
            boolean special = (bits & SPECIAL_BIT[t]) != 0;
            if (special) {
                sb.append(exec ? (t == 2 ? 't' : 's') : (t == 2 ? 'T' : 'S'));
            } else {
                sb.append(exec ? 'x' : '-');
            }
        }
        return sb.toString();
    }

    /**
     * Compact MT-style file size: whole bytes under 1 KB ({@code 33B},
     * {@code 141B}, {@code 808B}) and 2-decimal {@code K}/{@code M}/{@code G}/{@code T}
     * units above (e.g. {@code 50.57K}, {@code 580.88K}, {@code 24.13M}).
     */
    public static String formatCompactSize(long bytes) {
        if (bytes <= 0) return "0B";
        if (bytes < 1024L) return bytes + "B";
        double kb = 1024.0;
        double mb = kb * 1024.0;
        double gb = mb * 1024.0;
        double tb = gb * 1024.0;
        if (bytes >= tb) return String.format(java.util.Locale.US, "%.2fT", bytes / tb);
        if (bytes >= gb) return String.format(java.util.Locale.US, "%.2fG", bytes / gb);
        if (bytes >= mb) return String.format(java.util.Locale.US, "%.2fM", bytes / mb);
        return String.format(java.util.Locale.US, "%.2fK", bytes / kb);
    }
}
