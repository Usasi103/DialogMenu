package online.toraka.dialogmenu;

import java.net.URI;
import java.util.Set;

/**
 * Fullscreen resource-pack settings. When {@code use-unified-pack} is true (the default whenever
 * {@code pack-url} is empty), fullscreen menus reuse the unified resource pack delivered by
 * CraftEngine / ItemsAdder / Nexo / Oraxen / External / URL instead of starting a local HTTP server.
 */
public record FullscreenPackSettings(String bind, int port, String url, boolean useUnifiedPack) {

    /** Backwards-compatible 3-arg constructor: defaults to unified pack when {@code url} is blank. */
    public FullscreenPackSettings(String bind, int port, String url) {
        this(bind, port, url, url == null || url.isEmpty());
    }

    public static FullscreenPackSettings parse(String source) {
        var root = MenuConfigParser.yaml(source, "fullscreen.yml");
        Set<String> allowed = Set.of("pack-bind", "pack-port", "pack-url", "use-unified-pack");
        if (!allowed.containsAll(root.getKeys(false))) {
            throw new IllegalArgumentException(
                    "fullscreen.yml: 只允许 pack-bind、pack-port、pack-url 和 use-unified-pack");
        }
        if (!(root.get("pack-bind") instanceof String bind)
                || bind.isBlank()
                || !root.isInt("pack-port")
                || root.getInt("pack-port") < 1
                || root.getInt("pack-port") > 65535
                || !(root.get("pack-url") instanceof String url)) {
            throw new IllegalArgumentException("fullscreen.yml: 地址必须为字符串，端口必须在 1–65535 之间");
        }
        if (root.contains("use-unified-pack") && !root.isBoolean("use-unified-pack")) {
            throw new IllegalArgumentException("fullscreen.yml.use-unified-pack: 需要 true/false");
        }
        if (!url.isEmpty()) {
            URI uri;
            try {
                uri = URI.create(url);
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("fullscreen.yml.pack-url: 无效 URL", error);
            }
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || uri.getQuery() != null) {
                throw new IllegalArgumentException(
                        "fullscreen.yml.pack-url: 需要不含认证信息、查询或片段的 HTTP(S) 基础地址");
            }
        }
        boolean unified = root.getBoolean("use-unified-pack", url.isEmpty());
        return new FullscreenPackSettings(bind, root.getInt("pack-port"), url, unified);
    }
}
