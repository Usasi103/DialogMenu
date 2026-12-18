package online.toraka.dialogmenu;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

/** Compiled UI font metrics, spacing glyphs, slider glyph offsets, and text fitting for {@link DialogCanvas}. */
final class DialogCanvasMetrics {

    private static final Int2IntOpenHashMap METRICS = loadMetrics();
    private static final Component[] SPACE_CACHE = buildSpaceCache();
    private static final Component HALF_PLUS = Component.text("\uE7F0").font(DialogCanvas.FONT);
    private static final Component HALF_MINUS = Component.text("\uE7F1").font(DialogCanvas.FONT);

    private DialogCanvasMetrics() {}

    static int sliderGlyph(int count, int selected, int column) {
        Kt.require(count >= 2 && count <= 8 && column >= 0 && column < count);
        int index = selected >= 0 && selected < count ? selected : count;
        int offset = 0;
        for (int size = 2; size < count; size++) {
            offset += size * (size + 1);
        }
        return 0xE400 + offset + index * count + column;
    }

    private static Int2IntOpenHashMap loadMetrics() {
        Properties properties = new Properties();
        try (InputStream input = DialogCanvas.class.getResourceAsStream("/ui-metrics.properties")) {
            Kt.requireNotNull(input, () -> "Missing compiled UI font metrics");
            properties.load(input);
        } catch (IOException error) {
            throw Kt.sneaky(error);
        }
        Int2IntOpenHashMap map = new Int2IntOpenHashMap(properties.size());
        map.defaultReturnValue(Integer.MIN_VALUE);
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("glyph.")) {
                int glyph = Integer.parseInt(key.substring("glyph.".length()));
                map.put(glyph, Integer.parseInt(properties.getProperty(key)));
            }
        }
        return map;
    }

    private static Component[] buildSpaceCache() {
        Component[] cache = new Component[1025];
        for (int width = -512; width <= 512; width++) {
            cache[width + 512] =
                    Component.text(String.valueOf((char) (0xE800 + width + 512)))
                            .font(DialogCanvas.FONT);
        }
        return cache;
    }

    static int glyphWidth(int glyph) {
        int value = METRICS.get(glyph);
        if (value == Integer.MIN_VALUE) {
            throw new NumberFormatException("null");
        }
        return value;
    }

    static Component space(float width) {
        Kt.require(Float.isFinite(width) && width * 2 == (float) (int) (width * 2));
        int whole = (int) width;
        float fraction = width - whole;
        Component result = space(whole);
        if (fraction == 0f) {
            return result;
        }
        return result.append(fraction > 0 ? HALF_PLUS : HALF_MINUS);
    }

    static Component space(int width) {
        Kt.require(width >= -4096 && width <= 4096);
        if (width >= -512 && width <= 512) {
            return SPACE_CACHE[width + 512];
        }
        int step = Math.max(-512, Math.min(512, width));
        return SPACE_CACHE[step + 512].append(space(width - step));
    }

    static int textWidth(String text, int textSize, boolean bold, Key font) {
        if (textSize != 8) {
            return TitleFont.width(text, textSize) + (bold ? text.length() : 0);
        }
        return (int) Math.ceil(LabelMetrics.width(text, font, bold));
    }

    static String fit(String text, int pixels, int textSize, boolean bold, Key font) {
        StringBuilder result = new StringBuilder(text.length());
        if (textSize == 8) {
            float accumulated = 0f;
            for (int i = 0; i < text.length(); ) {
                int codepoint = text.codePointAt(i);
                int chars = Character.charCount(codepoint);
                float next = accumulated + LabelMetrics.width(codepoint, font, bold);
                if ((int) Math.ceil(next) > pixels) {
                    break;
                }
                accumulated = next;
                result.append(text, i, i + chars);
                i += chars;
            }
            return result.toString();
        }
        int accumulated = 0;
        for (int i = 0; i < text.length(); ) {
            int codepoint = text.codePointAt(i);
            int chars = Character.charCount(codepoint);
            String piece = text.substring(i, i + chars);
            int next = accumulated + TitleFont.width(piece, textSize) + (bold ? chars : 0);
            if (next > pixels) {
                break;
            }
            accumulated = next;
            result.append(piece);
            i += chars;
        }
        return result.toString();
    }
}
