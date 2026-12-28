package net.fataled.wynnstacks.client.label;

import net.fataled.wynnstacks.client.config.HudConfig;
import net.fataled.wynnstacks.client.util.LoggerUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MobLabelUtils {

    private static final double LABEL_RADIUS_XZ = 8.0;
    private static final double LABEL_RADIUS_Y = 30.0;

    private static final double MAX_HORIZONTAL_DISTANCE_SQ = 1.5 * 1.5;
    private static final double MIN_VERTICAL_OFFSET = 0.0;

    /** How many client ticks a parsed label result is reused for the same target entity. */
    private static final int CACHE_TICKS = 2;

    // Keep all lower-case; we lower candidate strings once.
    public static final List<String> PRIORITY_LABELS = List.of(
            "mummyboard", "virus", "accipientis", "matrojan", "titanium", "death metal", "mechorrupter", "robob",
            "cybel", "legendary", "yahya",
            "grootslang", "orphion", "colossus", "anomaly", "parasite",
            "argaddon", "witch", "guardian", "chained", "alkevö", "death", "strato", "qira", "aledar", "tasim",
            "psychomancer",
            "dummy");

    private static volatile int cachedSymbolVersion = -1;
    private static volatile int[] cachedEnabledSorted = new int[0];

    // Code points for stat symbols; keep as boxed ints unless you want to pull in
    // fastutil IntSets.
    // Just remove Winded
    // New fruma debudd hypoxia doesn't work for now
    // Not new but add whipped for summoner
    // Bleeding for aco not needed to be refreshed to frequently
    private static final int[] STAT_SYMBOLS_SORTED = {
            0x2620, 0x2694, 0x2699, 0x271C, 0xE015,
            0xE03A, 0xE03C, 0xE03D, 0xE03F, 0xE043, 0xE04B
    };

    // Combined parse cache: HUD rendering and sound detection both ask for the
    // same target several times per tick, and the HUD callback runs every frame.
    private static Entity cacheEntity;
    private static Object cacheLevel;
    private static int cacheSymbolVersion = Integer.MIN_VALUE;
    private static long cacheTick = Long.MIN_VALUE;
    private static LabelData cacheData = emptyData();

    private static final LabelData EMPTY_DATA = cacheData;

    private static LabelData emptyData() {
        return new LabelData("", List.of());
    }

    /** Result of a single label scan for a mob: its cleaned name and stat lines. */
    public record LabelData(String label, List<String> statLines) {
    }

    /*
     * =========================
     * Public API
     * =========================
     */

    public static boolean isPriority(String label) {
        if (label == null || label.isEmpty()) return false;
        for (String priority : PRIORITY_LABELS) {
            if (containsIgnoreCase(label, priority)) return true;
        }
        return false;
    }

    /**
     * Returns the cleaned label and stat lines of a mob. The result is cached for
     * a couple of ticks per entity, and a single scan produces both values.
     */
    public static LabelData getLabelData(Entity mob) {
        if (mob == null) return EMPTY_DATA;
        var level = mob.level();
        if (level == null) return EMPTY_DATA;

        long now = level.getGameTime();
        int symbolVersion = HudConfig.symbolVersion();
        if (cacheEntity == mob
                && cacheLevel == level
                && cacheSymbolVersion == symbolVersion
                && now >= cacheTick
                && now - cacheTick <= CACHE_TICKS) {
            return cacheData;
        }

        LabelData data = computeLabelData(mob, level);
        cacheEntity = mob;
        cacheLevel = level;
        cacheSymbolVersion = symbolVersion;
        cacheTick = now;
        cacheData = data;
        return data;
    }

    /** Invalidates the parse cache (e.g. after a config reset). */
    public static void invalidateCache() {
        cacheEntity = null;
        cacheLevel = null;
        cacheTick = Long.MIN_VALUE;
        cacheData = EMPTY_DATA;
    }

    public static List<String> getStatLines(Entity mob) {
        return getLabelData(mob).statLines();
    }

    public static String getEntityLabelName(Entity mob) {
        return getLabelData(mob).label();
    }

    private static LabelData computeLabelData(Entity mob, net.minecraft.world.level.Level level) {
        final Vec3 mobPos = mob.position();
        final AABB box = mob.getBoundingBox().inflate(LABEL_RADIUS_XZ, LABEL_RADIUS_Y, LABEL_RADIUS_XZ);

        // Collect candidates once. No component -> string conversion happens in the predicate.
        List<Display.TextDisplay> labels = level.getEntitiesOfClass(
                Display.TextDisplay.class, box, td -> true);

        if (labels.isEmpty())
            return EMPTY_DATA;

        final boolean debug = HudConfig.INSTANCE.debugMode;
        LinkedHashSet<String> allLines = new LinkedHashSet<>();
        LinkedHashSet<String> aboveLines = new LinkedHashSet<>();
        boolean anyLine = false;

        for (Display.TextDisplay td : labels) {
            Component text = getDisplayText(td);
            if (text == null)
                continue;
            String raw = text.getString();
            if (raw == null || raw.isBlank())
                continue;

            boolean above = isAboveMob(mobPos, td.position());

            // Manual line split (handles \n, \r and \r\n) without regex or a
            // stream allocation on every label.
            int lineStart = 0;
            int rawLen = raw.length();
            for (int i = 0; i <= rawLen; i++) {
                if (i < rawLen) {
                    char c = raw.charAt(i);
                    if (c != '\n' && c != '\r') continue;
                }
                if (i > lineStart) {
                    String part = raw.substring(lineStart, i);
                    String stripped = stripColors(part);
                    if (debug) {
                        LoggerUtils.info("Before removing unrenderable chars {}", stripped);
                    }
                    String cleaned = removeUnrenderableChars(stripped, true).trim();
                    if (debug) {
                        LoggerUtils.info("possible statline: {}", cleaned);
                    }
                    if (!cleaned.isEmpty()) {
                        anyLine = true;
                        if (!isProbablyDamageLineFast(cleaned)) {
                            allLines.add(cleaned);
                            if (above) {
                                aboveLines.add(cleaned);
                            }
                        }
                    }
                }
                if (i < rawLen && raw.charAt(i) == '\r' && i + 1 < rawLen && raw.charAt(i + 1) == '\n') {
                    i++;
                }
                lineStart = i + 1;
            }
        }

        if (!anyLine)
            return EMPTY_DATA;

        // Config-enabled symbols once
        final int[] enabled = enabledSymbols();

        // Filter/stat-chunk stripping in one pass
        ArrayList<String> out = new ArrayList<>(aboveLines.size());
        for (String line : aboveLines) {
            String pruned = removeDisabledStatChunks(line, enabled);
            if (pruned.isEmpty())
                continue;

            // keep only lines that still have at least one stat symbol + a digit
            if (debug) {
                LoggerUtils.info("pruned: {}", pruned);
            }
            if (containsAnyStatSymbol(pruned) && containsDigit(pruned)) {
                out.add(pruned);
            }
        }

        String label = findLabel(mob, allLines);

        return new LabelData(label, out.isEmpty() ? List.of() : List.copyOf(out));
    }

    private static String findLabel(Entity mob, LinkedHashSet<String> allLines) {
        ArrayList<String> candidates = new ArrayList<>(allLines.size());
        for (String s : allLines) {
            String t = s.trim();
            if (t.isEmpty())
                continue;

            if (hasSecondsTail(t))
                continue;
            if (t.regionMatches(true, 0, "x2", 0, 2))
                continue;
            if (IgnPattern.INSTANCE.getPattern().matcher(t).find())
                continue;

            candidates.add(t);
        }

        // Priority match
        for (String c : candidates) {
            if (isPriority(c))
                return c;
        }

        if (!candidates.isEmpty())
            return candidates.getFirst();

        // Fallback to mob display name (safe)
        Component disp = mob.getDisplayName();
        String fb = disp != null ? disp.getString() : "";
        fb = removeUnrenderableChars(stripColors(fb), false).trim().toLowerCase(Locale.ROOT);

        if (!fb.isEmpty() && !fb.startsWith("-") && !fb.startsWith("+")) {
            return fb;
        }
        return "";
    }

    private static Component getDisplayText(Display.TextDisplay td) {
        var state = td.textRenderState();
        return state != null ? state.text() : null;
    }

    /*
     * =========================
     * Helpers
     * =========================
     */

    private static boolean isAboveMob(Vec3 mobPos, Vec3 labelPos) {
        double dx = labelPos.x - mobPos.x;
        double dz = labelPos.z - mobPos.z;
        double horizontalSq = dx * dx + dz * dz;
        double verticalOffset = labelPos.y - mobPos.y;
        return horizontalSq <= MAX_HORIZONTAL_DISTANCE_SQ && verticalOffset >= MIN_VERTICAL_OFFSET;
    }

    public static String stripColors(String input) {
        if (input == null || input.isEmpty())
            return "";

        int len = input.length();
        int first = -1;
        for (int i = 0; i + 1 < len; i++) {
            if (input.charAt(i) == '§' && isColorCodeChar(input.charAt(i + 1))) {
                first = i;
                break;
            }
        }
        if (first < 0)
            return input;

        StringBuilder sb = new StringBuilder(len);
        sb.append(input, 0, first);
        for (int i = first; i < len; i++) {
            char c = input.charAt(i);
            if (c == '§' && i + 1 < len && isColorCodeChar(input.charAt(i + 1))) {
                i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static boolean isColorCodeChar(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'k' && c <= 'o') || c == 'r';
    }

    public static String removeUnrenderableChars(String input, boolean allowStatSymbols) {
        if (input == null || input.isEmpty())
            return "";

        int len = input.length();

        int firstBad = -1;
        int i = 0;
        while (i < len) {
            int codePoint = input.codePointAt(i);
            if (!isKeepable(codePoint, allowStatSymbols)) {
                firstBad = i;
                break;
            }
            i += Character.charCount(codePoint);
        }
        if (firstBad < 0) {
            return input;
        }

        StringBuilder sb = new StringBuilder(len);

        sb.append(input, 0, firstBad);

        i = firstBad;
        while (i < len) {
            int codePoint = input.codePointAt(i);
            int width = Character.charCount(codePoint);

            if (isKeepable(codePoint, allowStatSymbols)) {
                sb.appendCodePoint(codePoint);
            }

            i += width;
        }
        return sb.toString();
    }

    private static boolean isKeepable(int codePoint, boolean allowStatSymbols) {
        return (codePoint >= 32 && codePoint <= 126)
                || Character.isWhitespace(codePoint) || (allowStatSymbols && isStatSymbol(codePoint));
    }

    private static boolean isStatSymbol(int codePoint) {
        return Arrays.binarySearch(STAT_SYMBOLS_SORTED, codePoint) >= 0;
    }

    // Faster than running multiple regexes- cheap short-circuits first
    public static boolean isProbablyDamageLine(String s) {
        return isProbablyDamageLineFast(s);
    }

    private static boolean isProbablyDamageLineFast(String s) {
        if (s == null)
            return false;
        String line = s.trim();
        if (line.isEmpty())
            return false;

        // Strong early checks: short +/- numbers
        if (line.length() <= 8 && isShortSignedNumber(line))
            return true;

        if (containsIgnoreCase(line, "lv.")
                || containsIgnoreCase(line, "damage")
                || containsIgnoreCase(line, "bleed")
                || containsIgnoreCase(line, "burn"))
            return true;

        // trigger if starts with +/-/[ AND has a stat symbol somewhere
        char first = line.charAt(0);
        return (first == '+' || first == '[' || first == '-') && containsAnyStatSymbol(line);
    }

    /** Case-insensitive substring search without allocating a lower-cased copy. */
    private static boolean containsIgnoreCase(String haystack, String needleLower) {
        int max = haystack.length() - needleLower.length();
        for (int i = 0; i <= max; i++) {
            if (haystack.regionMatches(true, i, needleLower, 0, needleLower.length()))
                return true;
        }
        return false;
    }

    /** Matches the old \b\d+\s*s\b check without regex. */
    private static boolean hasSecondsTail(String s) {
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') continue;
            if (i > 0 && isWordChar(s.charAt(i - 1))) continue;

            int j = i + 1;
            while (j < n && s.charAt(j) >= '0' && s.charAt(j) <= '9') j++;

            int k = j;
            while (k < n && Character.isWhitespace(s.charAt(k))) k++;

            if (k < n && (s.charAt(k) == 's' || s.charAt(k) == 'S')) {
                int after = k + 1;
                if (after >= n || !isWordChar(s.charAt(after))) return true;
            }
            i = j - 1;
        }
        return false;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static boolean isShortSignedNumber(String line) {
        int len = line.length();
        if (len < 2) return false;
        char sign = line.charAt(0);
        if (sign != '+' && sign != '-') return false;

        int i = 1;
        boolean hasDigit = false;
        while (i < len) {
            char c = line.charAt(i);
            if (c < '0' || c > '9') break;
            hasDigit = true;
            i++;
        }
        if (!hasDigit) return false;

        while (i < len) {
            int cp = line.codePointAt(i);
            if (Character.isWhitespace(cp)) {
                i += Character.charCount(cp);
                continue;
            }
            int type = Character.getType(cp);
            if (type == Character.OTHER_SYMBOL || isPunctuation(type)) {
                i += Character.charCount(cp);
                continue;
            }
            return false;
        }
        return true;
    }

    private static boolean isPunctuation(int type) {
        return type == Character.CONNECTOR_PUNCTUATION
                || type == Character.DASH_PUNCTUATION
                || type == Character.START_PUNCTUATION
                || type == Character.END_PUNCTUATION
                || type == Character.INITIAL_QUOTE_PUNCTUATION
                || type == Character.FINAL_QUOTE_PUNCTUATION
                || type == Character.OTHER_PUNCTUATION;
    }

    private static boolean containsAnyStatSymbol(String s) {
        int len = s.length();
        for (int i = 0; i < len; ) {
            int cp = s.codePointAt(i);
            if (isStatSymbol(cp)) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    private static boolean containsDigit(String s) {
        int len = s.length();
        for (int i = 0; i < len; ) {
            int cp = s.codePointAt(i);
            if (Character.isDigit(cp)) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    private static int parseHex(String key) {
        String hex = key.startsWith("0x") || key.startsWith("0X") ? key.substring(2) : key;
        return Integer.parseInt(hex, 16);
    }

    private static int[] enabledSymbols() {
        int v = HudConfig.symbolVersion();
        if (v != cachedSymbolVersion) {
            Map<String, Boolean> chosen = HudConfig.INSTANCE.chosenSymbols;
            int[] tmp = new int[chosen.size()];
            int n = 0;
            for (var entry : chosen.entrySet()) {
                if (!Boolean.TRUE.equals(entry.getValue())) continue;
                try {
                    tmp[n++] = parseHex(entry.getKey());
                } catch (NumberFormatException ignored) {
                }
            }
            int[] sorted = Arrays.copyOf(tmp, n);
            Arrays.sort(sorted);
            cachedEnabledSorted = sorted;
            cachedSymbolVersion = v;
        }
        return cachedEnabledSorted;
    }

    private static String removeDisabledStatChunks(String line, int[] enabled) {
        if (line == null || line.isEmpty())
            return "";
        int len = line.length();
        StringBuilder out = new StringBuilder(len);
        boolean skipping = false;
        boolean firstOut = true;
        int i = 0;

        while (i < len) {
            while (i < len && Character.isWhitespace(line.charAt(i)))
                i++;
            if (i >= len)
                break;

            int tokenStart = i;
            int firstCodePoint = line.codePointAt(i);

            while (i < len && !Character.isWhitespace(line.charAt(i)))
                i++;

            boolean startsWithSymbol = Arrays.binarySearch(STAT_SYMBOLS_SORTED, firstCodePoint) >= 0;
            if (startsWithSymbol) {
                skipping = Arrays.binarySearch(enabled, firstCodePoint) < 0;
            }
            if (!skipping) {
                if (!firstOut)
                    out.append(' ');
                out.append(line, tokenStart, i);
                firstOut = false;
            }
        }

        return out.toString();
    }
}
