package online.toraka.dialogmenu;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.kyori.adventure.key.Key;

/** Advances compiled from the same bitmap and Unihex providers shipped in the pack. */
public final class LabelMetrics {

    private record Range(int end, float advance, float boldOffset) {}

    private record RawFont(String parent, TreeMap<Integer, Range> ranges) {}

    /** Pre-compiled read-only lookup table: O(1) for ASCII/Latin-1, primitive binary search for BMP/SMP. */
    private static final class CompiledFont {
        final CompiledFont parent;
        final float[] fastAdvance = new float[256];
        final float[] fastBold = new float[256];
        final boolean[] fastPresent = new boolean[256];
        final int[] starts;
        final int[] ends;
        final float[] advances;
        final float[] boldOffsets;

        CompiledFont(CompiledFont parent, TreeMap<Integer, Range> ranges) {
            this.parent = parent;
            int n = ranges.size();
            this.starts = new int[n];
            this.ends = new int[n];
            this.advances = new float[n];
            this.boldOffsets = new float[n];
            int idx = 0;
            for (Map.Entry<Integer, Range> entry : ranges.entrySet()) {
                int start = entry.getKey();
                Range r = entry.getValue();
                starts[idx] = start;
                ends[idx] = r.end();
                advances[idx] = r.advance();
                boldOffsets[idx] = r.boldOffset();
                idx++;
                if (start < 256) {
                    int lim = Math.min(255, r.end());
                    for (int cp = Math.max(0, start); cp <= lim; cp++) {
                        fastPresent[cp] = true;
                        fastAdvance[cp] = r.advance();
                        fastBold[cp] = r.boldOffset();
                    }
                }
            }
        }

        float glyphWidth(int codepoint, boolean bold) {
            if (codepoint >= 0 && codepoint < 256) {
                if (fastPresent[codepoint]) {
                    return fastAdvance[codepoint] + (bold ? fastBold[codepoint] : 0f);
                }
                return parent != null ? parent.glyphWidth(codepoint, bold) : (bold ? 7f : 6f);
            }
            int low = 0;
            int high = starts.length - 1;
            int candidate = -1;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                if (starts[mid] <= codepoint) {
                    candidate = mid;
                    low = mid + 1;
                } else {
                    high = mid - 1;
                }
            }
            if (candidate >= 0 && codepoint <= ends[candidate]) {
                return advances[candidate] + (bold ? boldOffsets[candidate] : 0f);
            }
            return parent != null ? parent.glyphWidth(codepoint, bold) : (bold ? 7f : 6f);
        }
    }

    private static final Map<Key, CompiledFont> FONTS = load();

    private LabelMetrics() {}

    private static Map<Key, CompiledFont> load() {
        Map<String, RawFont> raw = new HashMap<>();
        InputStream stream =
                Kt.requireNotNull(LabelMetrics.class.getResourceAsStream("/label-metrics.txt"));
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#") || Kt.isBlank(line)) {
                    continue;
                }
                List<String> parts = Kt.split(line, ' ');
                if (parts.get(0).equals("@")) {
                    String parent = parts.get(2).equals("-") ? null : parts.get(2);
                    raw.put(parts.get(1), new RawFont(parent, new TreeMap<>()));
                } else {
                    Kt.getValue(raw, parts.get(0))
                            .ranges()
                            .put(
                                    Integer.parseInt(parts.get(1)),
                                    new Range(
                                            Integer.parseInt(parts.get(2)),
                                            Float.parseFloat(parts.get(3)),
                                            Float.parseFloat(parts.get(4))));
                }
            }
        } catch (IOException error) {
            throw Kt.sneaky(error);
        }
        Map<String, CompiledFont> byName = new HashMap<>();
        Map<Key, CompiledFont> byKey = new HashMap<>();
        for (String name : raw.keySet()) {
            CompiledFont compiled = compile(name, raw, byName);
            byKey.put(Key.key(name), compiled);
        }
        return Map.copyOf(byKey);
    }

    private static CompiledFont compile(
            String name, Map<String, RawFont> raw, Map<String, CompiledFont> cache) {
        CompiledFont existing = cache.get(name);
        if (existing != null) {
            return existing;
        }
        RawFont spec = Kt.getValue(raw, name);
        CompiledFont parent = spec.parent() == null ? null : compile(spec.parent(), raw, cache);
        CompiledFont compiled = new CompiledFont(parent, spec.ranges());
        cache.put(name, compiled);
        return compiled;
    }

    private static CompiledFont fontData(Key font) {
        CompiledFont data = FONTS.get(font);
        if (data == null) {
            throw new java.util.NoSuchElementException("Key " + font.asString() + " is missing");
        }
        return data;
    }

    public static float width(int codepoint, Key font, boolean bold) {
        return fontData(font).glyphWidth(codepoint, bold);
    }

    public static float width(String text, Key font, boolean bold) {
        CompiledFont data = fontData(font);
        float width = 0f;
        for (int i = 0; i < text.length(); ) {
            int codepoint = text.codePointAt(i);
            width += data.glyphWidth(codepoint, bold);
            i += Character.charCount(codepoint);
        }
        return width;
    }
}
