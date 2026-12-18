package online.toraka.dialogmenu;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;

/** {@code config.yml.ResourcePack}: which pack gates the menus and who merges/sends it. */
public record MenuResourcePack(
        String name,
        String provider,
        String pack,
        String url,
        UUID uuid,
        String sha1,
        boolean requireLoaded,
        boolean autoInstall,
        String outputPath,
        String outputType) {

    private static final Set<String> AUTO =
            Kt.setOf("auto", "craftengine", "itemsadder", "nexo", "oraxen");
    private static final Set<String> PROVIDERS =
            Kt.setOf("auto", "craftengine", "itemsadder", "nexo", "oraxen", "url", "external");
    private static final Set<String> OUTPUT_TYPES = Kt.setOf("folder", "zip");
    private static final Pattern PACK_ID = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    private static final Pattern UUID_TEXT =
            Pattern.compile(
                    "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");
    private static final MenuResourcePack LEGACY =
            new MenuResourcePack("服务器资源包", "legacy", "", "", null, "", true, false, "", "folder");

    /** Backwards-compatible 8-arg constructor without custom BetterHud-style output overrides. */
    public MenuResourcePack(
            String name,
            String provider,
            String pack,
            String url,
            UUID uuid,
            String sha1,
            boolean requireLoaded,
            boolean autoInstall) {
        this(name, provider, pack, url, uuid, sha1, requireLoaded, autoInstall, "", "folder");
    }

    /** Kotlin default: Auto and pack-plugin providers install the bundled pack automatically. */
    public MenuResourcePack(
            String name,
            String provider,
            String pack,
            String url,
            UUID uuid,
            String sha1,
            boolean requireLoaded) {
        this(
                name,
                provider,
                pack,
                url,
                uuid,
                sha1,
                requireLoaded,
                AUTO.contains(provider),
                "",
                "folder");
    }

    /** Old configurations retain their previous gate until explicitly configured. */
    public static MenuResourcePack legacy() {
        return LEGACY;
    }

    /** {@code copy(provider = provider)}: preserves install and output settings. */
    public MenuResourcePack withProvider(String value) {
        return new MenuResourcePack(
                name,
                value,
                pack,
                url,
                uuid,
                sha1,
                requireLoaded,
                autoInstall,
                outputPath,
                outputType);
    }

    /** {@code copy(autoInstall = value)}. */
    public MenuResourcePack withAutoInstall(boolean value) {
        return new MenuResourcePack(
                name,
                provider,
                pack,
                url,
                uuid,
                sha1,
                requireLoaded,
                value,
                outputPath,
                outputType);
    }

    public boolean isPackPluginProvider() {
        return AUTO.contains(provider);
    }

    public static MenuResourcePack parse(ConfigurationSection section) {
        if (section == null) {
            return LEGACY;
        }
        String path = "config.yml.ResourcePack";
        Set<String> allowed =
                Kt.setOf(
                        "Name",
                        "Provider",
                        "Pack",
                        "URL",
                        "UUID",
                        "SHA1",
                        "RequireLoaded",
                        "AutoInstall",
                        "OutputPath",
                        "OutputType");
        Kt.require(
                Kt.minus(section.getKeys(false), allowed).isEmpty(),
                () -> path + ": 未知字段 " + Kt.minus(section.getKeys(false), allowed));
        String provider = Kt.lower(text(section, path, "Provider", "CraftEngine"));
        Kt.require(
                PROVIDERS.contains(provider),
                () ->
                        path
                                + ".Provider: Auto / CraftEngine / ItemsAdder / Nexo / Oraxen / URL / External");
        String name = text(section, path, "Name", "DialogMenu 菜单资源");
        Kt.require(Kt.isNotBlank(name), () -> path + ".Name: 不能为空");
        String pack = text(section, path, "Pack", "default");
        Kt.require(
                !(provider.equals("auto") || provider.equals("craftengine"))
                        || PACK_ID.matcher(pack).matches(),
                () -> path + ".Pack: 填写 CraftEngine 的包 ID");
        String url = text(section, path, "URL", "");
        if (!url.isEmpty()) {
            URI uri;
            try {
                uri = new URI(url);
            } catch (Exception error) {
                uri = null;
            }
            URI parsed = uri;
            Kt.require(
                    parsed != null
                            && Kt.setOf("http", "https").contains(parsed.getScheme())
                            && parsed.getHost() != null
                            && !parsed.getHost().isEmpty()
                            && parsed.getUserInfo() == null,
                    () -> path + ".URL: 需要 http/https 资源包直链");
        }
        Kt.require(!provider.equals("url") || !url.isEmpty(), () -> path + ".URL: URL 模式必须指定资源包直链");
        String rawId = text(section, path, "UUID", "");
        UUID id;
        if (!rawId.isEmpty()) {
            Kt.require(UUID_TEXT.matcher(rawId).matches(), () -> path + ".UUID: 无效 UUID");
            id = UUID.fromString(rawId);
        } else if (provider.equals("url")) {
            id = UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8));
        } else {
            id = null;
        }
        Kt.require(
                !provider.equals("external") || id != null,
                () -> path + ".UUID: External 模式必须填写发送方使用的包 UUID");
        String hash = Kt.lower(text(section, path, "SHA1", ""));
        Kt.require(
                hash.isEmpty() || SHA1.matcher(hash).matches(),
                () -> path + ".SHA1: 留空或填写 40 位 SHA-1");
        Kt.require(
                !section.contains("RequireLoaded") || section.isBoolean("RequireLoaded"),
                () -> path + ".RequireLoaded: true/false");
        Kt.require(
                !section.contains("AutoInstall") || section.isBoolean("AutoInstall"),
                () -> path + ".AutoInstall: true/false");
        String outputPath = text(section, path, "OutputPath", "");
        if (!outputPath.isEmpty()) {
            validateRelativeOutputPath(outputPath, path + ".OutputPath");
        }
        String outputType = Kt.lower(text(section, path, "OutputType", "folder"));
        Kt.require(OUTPUT_TYPES.contains(outputType), () -> path + ".OutputType: folder 或 zip");
        return new MenuResourcePack(
                name,
                provider,
                pack,
                url,
                id,
                hash,
                section.getBoolean("RequireLoaded", true),
                section.getBoolean("AutoInstall", AUTO.contains(provider)),
                outputPath,
                outputType);
    }

    private static void validateRelativeOutputPath(String raw, String field) {
        Kt.require(
                !raw.startsWith("/") && !raw.startsWith("\\") && raw.indexOf(':') < 0,
                () -> field + ": 必须是相对 plugins/ 的安全目录路径");
        String normalized = raw.replace('\\', '/');
        for (String part : Kt.split(normalized, '/')) {
            Kt.require(
                    !part.isEmpty() && !part.equals(".") && !part.equals(".."),
                    () -> field + ": 不能包含空段、. 或 ..");
        }
    }

    private static String text(
            ConfigurationSection section, String path, String key, String defaultValue) {
        Object value = section.get(key);
        if (value == null) {
            value = defaultValue;
        }
        Kt.require(
                value instanceof String text && Kt.noControl(text) && text.equals(Kt.trim(text)),
                () -> path + "." + key + ": 需要单行字符串");
        return (String) value;
    }
}
