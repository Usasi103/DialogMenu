package online.toraka.dialogmenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

/** Shared YAML validation and field-mapping helpers for {@link SimpleMenuParser}. */
final class SimpleMenuParserHelpers {

    /** A {@code [X 像素, Y 行号]} position from the simple format. */
    record Position(int x, int row) {}

    private SimpleMenuParserHelpers() {}

    static Position position(ConfigurationSection section, String key, String path) {
        if (!section.contains(key)) {
            return null;
        }
        List<?> values = section.getList(key);
        boolean valid = values != null && values.size() == 2;
        if (valid) {
            for (Object value : values) {
                if (!(value instanceof Integer number && number >= 0)) {
                    valid = false;
                    break;
                }
            }
        }
        Kt.require(valid, () -> path + "." + key + ": 使用 [X 像素, Y 行号]，每行 9 像素");
        return new Position((Integer) values.get(0), (Integer) values.get(1));
    }

    static void appearance(ConfigurationSection source, Map<String, Object> target, String path) {
        Position position = position(source, "Position", path);
        if (position != null) {
            target.put("x", position.x());
            target.put("row", position.row());
        }
        Map<String, String> renamed =
                Kt.mapOf(
                        "FontSize",
                        "font-size",
                        "Bold",
                        "bold",
                        "Width",
                        "width",
                        "Color",
                        "color");
        for (Map.Entry<String, String> entry : renamed.entrySet()) {
            String from = entry.getKey();
            String to = entry.getValue();
            if (source.contains(from)) {
                target.put(to, Kt.requireNotNull(source.get(from)));
            }
        }
    }

    static void keys(ConfigurationSection section, Set<String> allowed, String path) {
        Kt.require(
                Kt.minus(section.getKeys(false), allowed).isEmpty(),
                () -> path + ": 未知字段 " + Kt.minus(section.getKeys(false), allowed));
    }

    static List<String> strings(Object value, String path) {
        boolean valid = value instanceof List<?>;
        if (valid) {
            for (Object item : (List<?>) value) {
                if (!(item instanceof String text && Kt.isNotBlank(text) && Kt.noControl(text))) {
                    valid = false;
                    break;
                }
            }
        }
        Kt.require(valid, () -> path + ": 需要字符串列表");
        List<?> values = (List<?>) value;
        List<String> result = new ArrayList<>(values.size());
        for (Object item : values) {
            result.add((String) item);
        }
        return result;
    }

    static ConfigurationSection section(ConfigurationSection parent, String key, String path) {
        ConfigurationSection section = parent.getConfigurationSection(key);
        if (section == null) {
            throw Kt.error(path + "." + key + ": 缺少配置段");
        }
        return section;
    }

    static String optionalString(ConfigurationSection section, String key, String path) {
        if (!section.contains(key)) {
            return "";
        }
        Object value = section.get(key);
        Kt.require(
                value instanceof String text && Kt.isNotBlank(text) && Kt.noControl(text),
                () -> path + "." + key + ": 需要非空字符串");
        return (String) value;
    }
}
