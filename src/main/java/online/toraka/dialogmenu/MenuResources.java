package online.toraka.dialogmenu;

import dev.keystone.task.Tasks;
import java.io.File;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;

/** Collects and packages menu font glyphs, textures, and shader assets. */
public final class MenuResources {

    /** Cached CraftEngine reflection handles bound to the active plugin instance. */
    private static final class CraftEngineHandles {
        final Plugin plugin;
        final MethodHandle instance;
        final MethodHandle packManager;
        final MethodHandle resourcePackHosts;
        final MethodHandle networkManager;
        final MethodHandle getOnlineUser;
        final MethodHandle requestDownloadLink;
        final MethodHandle dataUuid;

        CraftEngineHandles(Plugin plugin) throws ReflectiveOperationException {
            this.plugin = plugin;
            ClassLoader loader = plugin.getClass().getClassLoader();
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            Class<?> engineClass =
                    loader.loadClass("net.momirealms.craftengine.core.plugin.CraftEngine");
            Class<?> managerClass =
                    loader.loadClass("net.momirealms.craftengine.core.pack.PackManager");
            Class<?> networkClass =
                    loader.loadClass(
                            "net.momirealms.craftengine.core.plugin.network.NetworkManager");
            Class<?> userClass =
                    loader.loadClass("net.momirealms.craftengine.core.plugin.network.NetWorkUser");
            Class<?> hostClass =
                    loader.loadClass("net.momirealms.craftengine.core.pack.host.ResourcePackHost");
            Class<?> dataClass =
                    loader.loadClass(
                            "net.momirealms.craftengine.core.pack.host.ResourcePackDownloadData");
            this.instance =
                    lookup.findStatic(engineClass, "instance", MethodType.methodType(engineClass));
            this.packManager =
                    lookup.findVirtual(
                            engineClass, "packManager", MethodType.methodType(managerClass));
            this.resourcePackHosts =
                    lookup.findVirtual(
                            managerClass, "resourcePackHosts", MethodType.methodType(Map.class));
            this.networkManager =
                    lookup.findVirtual(
                            engineClass, "networkManager", MethodType.methodType(networkClass));
            this.getOnlineUser =
                    lookup.findVirtual(
                            networkClass,
                            "getOnlineUser",
                            MethodType.methodType(userClass, UUID.class));
            this.requestDownloadLink =
                    lookup.findVirtual(
                            hostClass,
                            "requestResourcePackDownloadLink",
                            MethodType.methodType(CompletableFuture.class, userClass));
            this.dataUuid =
                    lookup.findVirtual(dataClass, "uuid", MethodType.methodType(UUID.class));
        }
    }

    private static MenuResourcePack current = MenuResourcePack.legacy();
    private static final PackLoadTracker TRACKER = new PackLoadTracker();
    private static final Map<UUID, UUID> REQUESTS = new HashMap<>();
    private static File dataDirectory;
    private static ResourcePackInstallResult installation;
    private static ResourcePackProvider detectedProvider;
    private static volatile CraftEngineHandles craftEngineHandles;
    private static volatile boolean running = true;

    private MenuResources() {}

    public static MenuResourcePack current() {
        return current;
    }

    static PackLoadTracker tracker() {
        return TRACKER;
    }

    /**
     * True when fullscreen menus should reuse the unified resource pack delivered by CraftEngine,
     * ItemsAdder, Nexo, Oraxen, External, or URL instead of starting a redundant local HTTP server.
     */
    public static boolean useUnifiedPackForFullscreen(FullscreenPackSettings settings) {
        if (settings == null) {
            return true;
        }
        return settings.useUnifiedPack();
    }

    public static void initializeResources(File directory) {
        dataDirectory = directory;
        prepareResources();
    }

    private static void prepareResources() {
        File folder = dataDirectory;
        if (folder == null) {
            return;
        }
        try {
            byte[] bytes;
            try (InputStream input =
                    Kt.requireNotNull(
                            MenuResources.class
                                    .getClassLoader()
                                    .getResourceAsStream(BundledResourcePack.RESOURCE),
                            () -> "JAR 缺少内置资源包，请使用完整构建的 DialogMenu JAR")) {
                bytes = input.readAllBytes();
            }
            // BundledResourcePack is short-lived: archive and unpacked entry bytes are released
            // immediately after synchronization instead of staying resident on the heap.
            BundledResourcePack installer = new BundledResourcePack(folder.toPath(), bytes);
            List<AvailableResourceProvider> available = new ArrayList<>();
            for (ResourcePackProvider provider : ResourcePackProvider.values()) {
                Plugin plugin = Bukkit.getPluginManager().getPlugin(provider.pluginName());
                if (plugin != null && plugin.isEnabled()) {
                    available.add(
                            new AvailableResourceProvider(
                                    provider,
                                    plugin.getDataFolder().toPath().toAbsolutePath().normalize()));
                }
            }
            AvailableResourceProvider selected = BundledResourcePack.select(current, available);
            AvailableResourceProvider detected = BundledResourcePack.detect(current, available);
            detectedProvider = detected != null ? detected.provider() : null;
            AvailableResourceProvider prepared =
                    selected != null
                            ? AvailableResourceProvider.read(
                                    selected.provider(), selected.directory())
                            : null;
            String mcVersion = Bukkit.getServer() != null ? Bukkit.getMinecraftVersion() : "";
            installation =
                    installer.install(
                            current,
                            prepared != null
                                    ? Kt.listOf(prepared)
                                    : Kt.<AvailableResourceProvider>listOf(),
                            mcVersion);
            ResourcePackInstallResult result = Kt.requireNotNull(installation);
            AvailableResourceProvider provider = result.provider();
            if (provider != null) {
                MenuLog.info(
                        "资源包接入 "
                                + provider.provider().pluginName()
                                + "："
                                + result.changed()
                                + " 个文件已更新；原有自定义文件保留。");
                if (result.changed() > 0 || !result.conflicts().isEmpty()) {
                    MenuLog.info(provider.provider().instructions());
                }
            } else if (current.autoInstall() && !current.outputPath().isEmpty()) {
                MenuLog.info(
                        "资源包已输出到 plugins/"
                                + current.outputPath()
                                + "（"
                                + current.outputType()
                                + "）："
                                + result.changed()
                                + " 个文件已更新。");
            } else {
                MenuLog.info("内置资源包导出位置：" + result.exportedZip() + "。");
                if (current.isPackPluginProvider()) {
                    if (!current.autoInstall() && detectedProvider != null) {
                        MenuLog.info(
                                "检测到 "
                                        + detectedProvider.pluginName()
                                        + "，AutoInstall: false 已停止自动写入；请自行合并并重新生成、发送。");
                    } else {
                        MenuLog.info(
                                "未检测到受支持的资源包插件。请把 ZIP 合并到 CraftEngine / ItemsAdder / Nexo / Oraxen 等发送方，或配置 Provider: URL 后使用 /dmenu pack。导出文件不代表已发送。");
                    }
                }
            }
            if (!result.conflicts().isEmpty()) {
                MenuLog.warning("资源包有 " + result.conflicts().size() + " 处冲突，未覆盖用户资源：");
                for (String conflict : result.conflicts()) {
                    MenuLog.warning(conflict);
                }
            }
            if ((current.provider().equals("auto")
                            || current.provider().equals("itemsadder")
                            || current.provider().equals("nexo")
                            || current.provider().equals("oraxen"))
                    && current.requireLoaded()
                    && !effective().provider().equals("craftengine")
                    && !effective().provider().equals("external")) {
                MenuLog.warning(
                        current.provider()
                                + " + RequireLoaded: true 无法确认菜单资源包：请填写发送方实际 UUID，配置可用 CraftEngine 包，或使用 RequireLoaded: false。");
            }
        } catch (Exception error) {
            installation = null;
            MenuLog.warning("内置资源包安装未完成：" + error.getMessage() + "；菜单发送配置保持不变。");
        }
    }

    private static MenuResourcePack effective() {
        if (!current.isPackPluginProvider() || current.provider().equals("craftengine")) {
            return current;
        }
        if (current.uuid() != null) {
            return current.withProvider("external");
        }
        if (current.provider().equals("auto")
                && detectedProvider == ResourcePackProvider.CRAFT_ENGINE) {
            return current.withProvider("craftengine");
        }
        return current;
    }

    public static void install(MenuResourcePack next) {
        running = true;
        if (!current.equals(next)) {
            REQUESTS.clear();
            if (current.provider().equals("url")
                    && next.provider().equals("url")
                    && Objects.equals(current.uuid(), next.uuid())
                    && (!current.url().equals(next.url()) || !current.sha1().equals(next.sha1()))) {
                TRACKER.invalidate(Kt.requireNotNull(next.uuid()));
            }
            MenuDialog.shutdown();
            TemplateDialog.shutdown();
        }
        current = next;
        prepareResources();
    }

    public static void open(Player player, Runnable action) {
        if (DialogMenu.fullscreen() != null
                && DialogMenu.fullscreen().beforeDialog(player, () -> open(player, action))) return;
        openDirect(player, action);
    }

    /** Gate entry for fullscreen menus using the unified pack without closing fullscreen first. */
    public static void openFullscreen(Player player, Runnable action) {
        openDirect(player, action);
    }

    private static void openDirect(Player player, Runnable action) {
        UUID request = UUID.randomUUID();
        REQUESTS.put(player.getUniqueId(), request);
        MenuResourcePack configured = current;
        MenuResourcePack config = effective();
        if (!config.requireLoaded()) {
            action.run();
            return;
        }
        if (config.provider().equals("legacy")) {
            if (player.getResourcePackStatus()
                    == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
                action.run();
            } else {
                player.sendMessage("请先加载" + config.name() + "，再打开菜单。");
            }
            return;
        }
        if (config.isPackPluginProvider() && !config.provider().equals("craftengine")) {
            player.sendMessage(
                    "菜单资源包尚未配置加载校验。请联系服主设置发送方的 ResourcePack.UUID，或关闭 RequireLoaded；内置资源包仅导出并未自动发送。");
            return;
        }
        if (!config.provider().equals("craftengine")) {
            if (TRACKER.contains(
                    player.getUniqueId(), Kt.setOf(Kt.requireNotNull(config.uuid())))) {
                action.run();
            } else {
                missing(player, config);
            }
            return;
        }
        craftEngineIds(player, config)
                .whenComplete(
                        (ids, error) -> {
                            if (!running) {
                                return;
                            }
                            Tasks.run(
                                    () -> {
                                        if (!player.isOnline()
                                                || !current.equals(configured)
                                                || !request.equals(
                                                        REQUESTS.get(player.getUniqueId()))
                                                || !player.hasPermission("playersettings.use")) {
                                            return;
                                        }
                                        REQUESTS.remove(player.getUniqueId());
                                        if (error != null) {
                                            player.sendMessage(
                                                    "无法确认"
                                                            + config.name()
                                                            + "：请检查 CraftEngine 资源包 "
                                                            + config.pack()
                                                            + " 的配置和托管状态。");
                                            MenuLog.warning(
                                                    "CraftEngine 包 "
                                                            + config.pack()
                                                            + " 无法解析："
                                                            + error.getClass().getSimpleName());
                                        } else if (TRACKER.contains(player.getUniqueId(), ids)) {
                                            action.run();
                                        } else {
                                            missing(player, config);
                                        }
                                    });
                        });
    }

    /** A fullscreen request supersedes an asynchronous Dialog resource-pack check. */
    public static void cancelOpen(Player player) {
        REQUESTS.remove(player.getUniqueId());
    }

    private static void missing(Player player, MenuResourcePack config) {
        player.sendMessage(
                "请先加载指定资源包“"
                        + config.name()
                        + "”，再打开菜单。"
                        + (config.provider().equals("url") ? "可使用 /dmenu pack 下载。" : ""));
    }

    public static void send(Player player) {
        MenuResourcePack config = effective();
        if (config.isPackPluginProvider() && !config.provider().equals("craftengine")) {
            ResourcePackInstallResult result = installation;
            if (result == null || !Files.isRegularFile(result.exportedZip())) {
                player.sendMessage("菜单资源导出或安装尚未完成，请服主检查控制台错误；/dmenu pack 未发送资源包。");
                return;
            }
            ResourcePackProvider provider =
                    installation != null && installation.provider() != null
                            ? installation.provider().provider()
                            : null;
            player.sendMessage(
                    provider == null
                            ? "菜单资源已导出到 plugins/DialogMenu/resourcepack/DialogMenu-resourcepack.zip。请由服主合并并发送，或配置 URL 直链；/dmenu pack 尚未发送资源包。"
                            : "菜单资源已接入 "
                                    + provider.pluginName()
                                    + "。"
                                    + provider.instructions()
                                    + "资源包须由该插件发送。");
            return;
        }
        if (!config.provider().equals("url")) {
            player.sendMessage(
                    "所需资源包："
                            + config.name()
                            + "；来源 "
                            + config.provider()
                            + (config.provider().equals("craftengine")
                                    ? "，包 ID：" + config.pack() + "。由 CraftEngine 发送。"
                                    : "。由配置的发送方提供。"));
            return;
        }
        byte[] bytes = null;
        if (!config.sha1().isEmpty()) {
            String hex = config.sha1();
            bytes = new byte[(hex.length() + 1) / 2];
            for (int i = 0; i < bytes.length; i++) {
                int end = Math.min(hex.length(), i * 2 + 2);
                bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, end), 16);
            }
        }
        player.addResourcePack(
                Kt.requireNotNull(config.uuid()), config.url(), bytes, config.name(), false);
    }

    private static CraftEngineHandles resolveCraftEngine(Plugin plugin)
            throws ReflectiveOperationException {
        CraftEngineHandles cached = craftEngineHandles;
        if (cached != null && cached.plugin == plugin) {
            return cached;
        }
        CraftEngineHandles created = new CraftEngineHandles(plugin);
        craftEngineHandles = created;
        return created;
    }

    @SuppressWarnings("unchecked")
    private static CompletableFuture<Set<UUID>> craftEngineIds(
            Player player, MenuResourcePack config) {
        try {
            Plugin plugin = Kt.requireNotNull(Bukkit.getPluginManager().getPlugin("CraftEngine"));
            Kt.require(plugin.isEnabled());
            CraftEngineHandles handles = resolveCraftEngine(plugin);
            Object engine = handles.instance.invoke();
            Object manager = handles.packManager.invoke(engine);
            Map<?, ?> hosts = (Map<?, ?>) handles.resourcePackHosts.invoke(manager);
            Object host = Kt.requireNotNull(hosts.get(config.pack()));
            Object network = handles.networkManager.invoke(engine);
            Object user =
                    Kt.requireNotNull(handles.getOnlineUser.invoke(network, player.getUniqueId()));
            CompletableFuture<Object> future =
                    (CompletableFuture<Object>) handles.requestDownloadLink.invoke(host, user);
            return future.orTimeout(10, TimeUnit.SECONDS)
                    .thenApply(
                            data -> {
                                Set<UUID> ids = new LinkedHashSet<>();
                                for (Object entry : (List<?>) data) {
                                    try {
                                        ids.add((UUID) handles.dataUuid.invoke(entry));
                                    } catch (Throwable error) {
                                        if (error instanceof Error err) throw err;
                                        throw Kt.sneaky(error);
                                    }
                                }
                                Kt.require(!ids.isEmpty());
                                return ids;
                            });
        } catch (Exception | LinkageError error) {
            return CompletableFuture.failedFuture(error);
        } catch (Throwable error) {
            if (error instanceof Error err) throw err;
            return CompletableFuture.failedFuture(error);
        }
    }

    static void status(PlayerResourcePackStatusEvent event) {
        TRACKER.record(
                event.getPlayer().getUniqueId(),
                event.getID(),
                event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
    }

    static void quit(PlayerQuitEvent event) {
        TRACKER.forget(event.getPlayer().getUniqueId());
        REQUESTS.remove(event.getPlayer().getUniqueId());
    }

    public static void shutdown() {
        running = false;
        REQUESTS.clear();
        TRACKER.clear();
        dataDirectory = null;
        installation = null;
        detectedProvider = null;
        craftEngineHandles = null;
    }
}
