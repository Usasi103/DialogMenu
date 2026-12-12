package online.toraka.dialogmenu;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

/** Compiled UI font metrics, spacing glyphs, slider glyph offsets, and text fitting for {@link DialogCanvas}. */
final class DialogCanvasMetrics {

    private static final Properties METRICS = loadMetrics();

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

    private static Properties loadMetrics() {
        Properties properties = new Properties();
        try (InputStream input = DialogCanvas.class.getResourceAsStream("/ui-metrics.properties")) {
            Kt.requireNotNull(input, () -> "Missing compiled UI font metrics");
            properties.load(input);
        } catch (IOException error) {
            throw Kt.sneaky(error);
        }
        return properties;
    }

    static int glyphWidth(int glyph) {
        return Integer.parseInt(METRICS.getProperty("glyph." + glyph));
    }

    static Component space(float width) {
        Kt.require(Float.isFinite(width) && width * 2 == (float) (int) (width * 2));
        int whole = (int) width;
        float fraction = width - whole;
        Component result = space(whole);
        if (fraction == 0f) {
            return result;
        }
        String glyph = fraction > 0 ? "\uE7F0" : "\uE7F1";
        return result.append(Component.text(glyph).font(DialogCanvas.FONT));
    }

    static Component space(int width) {
        Kt.require(width >= -4096 && width <= 4096);
        if (width < -512 || width > 512) {
            int step = Math.max(-512, Math.min(512, width));
            return space(step).append(space(width - step));
        }
        return Component.text(String.valueOf((char) (0xE800 + width + 512)))
                .font(DialogCanvas.FONT);
    }

    static int textWidth(String text, int textSize, boolean bold, Key font) {
        if (textSize != 8) {
            return TitleFont.width(text, textSize) + (bold ? text.length() : 0);
        }
        return (int) Math.ceil(LabelMetrics.width(text, font, bold));
    }

    static String fit(String text, int pixels, int textSize, boolean bold, Key font) {
        StringBuilder result = new StringBuilder();
        for (int codepoint : text.codePoints().toArray()) {
            String character = new String(Character.toChars(codepoint));
            if (textWidth(result + character, textSize, bold, font) > pixels) {
                break;
            }
            result.append(character);
        }
        return result.toString();
    }
}
