package online.toraka.dialogmenu;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import net.kyori.adventure.key.Key;

/** Built-in sprite skin descriptors used by dialog templates. */
public final class TemplateSkins {

    private static final Properties questMetrics = load("/quest-skins.properties");
    private static final Properties questTreeMetrics = load("/quest-tree-skins.properties");
    private static final Properties metrics = load("/template-skins.properties");
    private static final Key font = Key.key("dialogmenu_dialogue:ui");
    private static final Key QUEST_FONT = Key.key("dialogmenu_dialogue:quest_ui");
    private static final Key QUEST_TREE_UI_FONT = Key.key("dialogmenu_dialogue:quest_tree_ui");
    private static final Key QUEST_TREE_ICON_FONT = Key.key("dialogmenu_dialogue:quest_tree_icons");
    private static final Map<String, DialogCanvas.Skin> CACHE = buildCache();

    private TemplateSkins() {}

    private static Properties load(String resource) {
        Properties properties = new Properties();
        try (InputStream input =
                Kt.requireNotNull(TemplateSkins.class.getResourceAsStream(resource))) {
            properties.load(input);
        } catch (IOException error) {
            throw Kt.sneaky(error);
        }
        return properties;
    }

    private static Map<String, DialogCanvas.Skin> buildCache() {
        Map<String, DialogCanvas.Skin> result = new HashMap<>();
        populate(result, metrics, font, false);
        populate(result, questMetrics, QUEST_FONT, false);
        populate(result, questTreeMetrics, QUEST_TREE_UI_FONT, true);
        return Map.copyOf(result);
    }

    private static void populate(
            Map<String, DialogCanvas.Skin> target,
            Properties source,
            Key defaultFont,
            boolean questTree) {
        for (String key : source.stringPropertyNames()) {
            if (key.startsWith("slice.")) {
                continue;
            }
            String metric = source.getProperty(key);
            List<String> raw = Kt.split(metric, ',');
            int[] parts = new int[raw.size()];
            for (int i = 0; i < raw.size(); i++) {
                parts[i] = Integer.parseInt(raw.get(i));
            }
            List<Integer> advances = new ArrayList<>(Math.max(0, parts.length - 4));
            for (int i = 4; i < parts.length; i++) {
                advances.add(parts[i]);
            }
            Key skinFont =
                    questTree && key.startsWith("quest-tree-icon-")
                            ? QUEST_TREE_ICON_FONT
                            : defaultFont;
            target.put(
                    key,
                    new DialogCanvas.Skin(
                            parts[0],
                            parts[1],
                            parts[2],
                            skinFont,
                            List.copyOf(advances),
                            parts[3]));
        }
    }

    private static String skinId(String theme) {
        return "stone".equals(theme) ? "amethyst" : theme;
    }

    public static Key font() {
        return font;
    }

    public static DialogCanvas.Skin get(String theme, String name) {
        String key = name.startsWith("quest-tree-") ? name : skinId(theme) + "." + name;
        DialogCanvas.Skin skin = CACHE.get(key);
        Kt.requireNotNull(skin, () -> "未知贴图 " + theme + "." + name);
        return skin;
    }

    /** Button looks compiled with edge and fill slices, so they can take any width. */
    public static boolean resizable(String theme, String name) {
        return metrics.getProperty("slice." + skinId(theme) + "." + name) != null;
    }

    /**
     * The sprite at {@code width}: its left edge, the widest fills of its middle column that add
     * up to the rest, then its right edge. Its own width keeps the whole glyph.
     */
    public static DialogCanvas.Skin get(String theme, String name, int width) {
        DialogCanvas.Skin skin = get(theme, name);
        if (width == skin.width()) {
            return skin;
        }
        String metric =
                Kt.requireNotNull(
                        metrics.getProperty("slice." + skinId(theme) + "." + name),
                        () -> "贴图不能调整宽度 " + theme + "." + name);
        // glyph,width,advance per piece: left edge, right edge, then the fills.
        List<Integer> parts = new ArrayList<>();
        for (String part : Kt.split(metric, ',')) {
            parts.add(Integer.parseInt(part));
        }
        List<DialogCanvas.Slice> pieces = new ArrayList<>();
        for (int index = 0; index + 2 < parts.size(); index += 3) {
            pieces.add(
                    new DialogCanvas.Slice(
                            parts.get(index), parts.get(index + 1), parts.get(index + 2)));
        }
        DialogCanvas.Slice left = pieces.get(0);
        DialogCanvas.Slice right = pieces.get(1);
        List<DialogCanvas.Slice> fills = new ArrayList<>(pieces.subList(2, pieces.size()));
        fills.sort(Comparator.comparingInt(DialogCanvas.Slice::width).reversed());
        List<DialogCanvas.Slice> slices = new ArrayList<>();
        slices.add(left);
        int remaining = width - left.width() - right.width();
        for (DialogCanvas.Slice fill : fills) {
            for (; remaining >= fill.width(); remaining -= fill.width()) {
                slices.add(fill);
            }
        }
        Kt.require(remaining == 0, () -> "贴图 " + theme + "." + name + " 拼不出宽度 " + width);
        slices.add(right);
        return skin.withSlices(width, List.copyOf(slices));
    }
}
