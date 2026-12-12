package online.toraka.dialogmenu;

import dev.keystone.update.UpdateChecker;
import dev.keystone.update.UpdateSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** Validate the settings actually used by the checker; the old interval/token keys stay unused. */
final class StartupUpdates {
    private StartupUpdates() {}

    static void validate(String source) {
        YamlConfiguration yaml = MenuConfigParser.yaml(source, "update-check.yml");
        for (String key :
                Kt.listOf("enabled", "include-prereleases", "notify-console", "notify-admins")) {
            Kt.require(
                    !yaml.contains(key) || yaml.isBoolean(key),
                    () -> "update-check.yml." + key + ": 需要 true/false");
        }
        Object delay = yaml.get("startup-delay-seconds");
        Kt.require(
                delay == null
                        || (delay instanceof Integer || delay instanceof Long)
                                && ((Number) delay).longValue() >= 0
                                && ((Number) delay).longValue() <= 3600,
                () -> "update-check.yml.startup-delay-seconds: 需要 0..3600 范围内整数");
    }

    /** Starts the Keystone update checker with in-memory defaults without touching disk. */
    static void startDefaults(Plugin plugin) {
        UpdateChecker.start(
                plugin,
                "Usasi103/DialogMenu",
                new UpdateSettings(true, DialogMenu.UPDATE_CHECK_HOURS, 60L, true, true, false));
    }
}
