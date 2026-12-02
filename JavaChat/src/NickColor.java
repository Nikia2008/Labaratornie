import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

enum NickColor {
    CYAN(36), RED(31), GREEN(32), YELLOW(33), BLUE(94), MAGENTA(35), WHITE(37);

    private static final NickColor[] PALETTE = values();
    private static final char FIRST_MARKER = 0x10;
    private static final char LAST_MARKER = (char) (FIRST_MARKER + PALETTE.length - 1);
    private static final char END_MARKER = 0x1f;
    static final Pattern MARKED_NAME = Pattern.compile(
            "([" + FIRST_MARKER + "-" + LAST_MARKER + "])([\\p{L}\\p{N}_-]{1,24})" + END_MARKER);

    private final int ansiCode;

    NickColor(int ansiCode) {
        this.ansiCode = ansiCode;
    }

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    String marked(String nickname) {
        return String.valueOf((char) (FIRST_MARKER + ordinal())) + nickname + END_MARKER;
    }

    static NickColor fromMarker(char marker) {
        return PALETTE[marker - FIRST_MARKER];
    }

    static NickColor parse(String key) {
        try {
            return valueOf(key.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    static String choices() {
        return Arrays.stream(PALETTE).map(NickColor::key).collect(Collectors.joining(", "));
    }

    String ansi() {
        return "\u001b[" + ansiCode + "m";
    }
}
