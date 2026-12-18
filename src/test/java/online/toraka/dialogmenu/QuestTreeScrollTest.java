package online.toraka.dialogmenu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies scrollable quest-tree demo, 26.3+26.4 version support, unified pack delegation, and hot-path caches. */
class QuestTreeScrollTest {

    @Test
    @DisplayName(
            "demo-quest-tree parses as 44-row scrollable canvas with mystery '?' locked nodes and native footer")
    void demoQuestTreeParsesAndRendersScrollableCanvas() {
        String source = MenuRepository.resource("catalog/menus/demo-quest-tree.yml");
        String config = MenuRepository.resource("catalog/config.yml");
        MenuCatalog catalog =
                MenuCatalogParser.parse(
                        config,
                        Map.of(
                                "demo-settings",
                                MenuRepository.resource("catalog/menus/demo-settings.yml"),
                                "demo-quest-tree",
                                source));
        CatalogMenu menu = catalog.menus().get("demo-quest-tree");
        assertNotNull(menu);
        DialogTemplate main = menu.canvas().get("main");
        assertNotNull(main);
        assertEquals(552, main.width());
        assertEquals(44, main.rows());
        assertTrue(main.hideFocus());
        assertEquals("关闭", main.footer());

        // Default state: farm=active -> Tier 4 mid node is locked '?' with NO task hint
        Map<String, String> defaultValues = main.values(Map.of());
        DialogCanvas initialCanvas =
                TemplateRenderer.render(
                        main,
                        defaultValues,
                        s -> s,
                        new RichMenuText(),
                        action -> ClickEvent.runCommand("/noop " + action));
        Component built = initialCanvas.build();
        assertNotNull(built);
        // Verify locked mystery node has a hover-only Hit with '???' and NO click action
        boolean foundMysteryHover = false;
        for (DialogCanvas.Hit hit : initialCanvas.hits()) {
            if (hit.action() == null && hit.tooltip() != null) {
                String plain = PlainTextComponentSerializer.plainText().serialize(hit.tooltip());
                if (plain.contains("???") && plain.contains("完成前置任务后解锁")) {
                    foundMysteryHover = true;
                    assertFalse(plain.contains("钓"), "Locked mystery tooltip must not spoil task");
                }
            }
        }
        assertTrue(foundMysteryHover, "Expected hover-only mystery tooltip on locked future nodes");

        // Advancing farm=done unlocks the Tier 4 fishing node and reveals its real task tooltip
        Map<String, String> progressed =
                Map.of("farm", "done", "wood", "active", "combat", "active");
        DialogCanvas unlockedCanvas =
                TemplateRenderer.render(
                        main,
                        progressed,
                        s -> s,
                        new RichMenuText(),
                        action -> ClickEvent.runCommand("/noop " + action));
        boolean foundRevealedFishing = false;
        for (DialogCanvas.Hit hit : unlockedCanvas.hits()) {
            if (hit.tooltip() != null) {
                String plain = PlainTextComponentSerializer.plainText().serialize(hit.tooltip());
                if (plain.contains("河畔垂钓")) {
                    foundRevealedFishing = true;
                }
            }
        }
        assertTrue(foundRevealedFishing, "Expected Tier 4 fishing node to reveal once farm=done");
    }

    @Test
    @DisplayName("SupportedVersions accepts Paper 26.3 and 26.4 point releases")
    void supportedVersionsHandles263And264() {
        assertTrue(SupportedVersions.supportsFullscreen("26.3"));
        assertTrue(SupportedVersions.supportsFullscreen("26.3.1"));
        assertTrue(SupportedVersions.supportsFullscreen("26.4"));
        assertTrue(SupportedVersions.supportsFullscreen("26.4.1"));
        assertFalse(SupportedVersions.supportsFullscreen("26.2"));
        assertFalse(SupportedVersions.is26_4("26.3"));
        assertTrue(SupportedVersions.is26_4("26.4"));
        assertTrue(SupportedVersions.is26_4("26.4.1"));
    }

    @Test
    @DisplayName(
            "BetterHud-style pack providers, OutputPath, OutputType and 26.4 shader overlay work cleanly")
    void unifiedPackProvidersAndOverlayWork(@TempDir Path temp) throws Exception {
        MenuResourcePack ia =
                MenuResourcePack.parse(
                        MenuConfigParser.yaml(
                                "Provider: ItemsAdder\nOutputType: folder\nRequireLoaded: false\n",
                                "rp"));
        assertEquals("itemsadder", ia.provider());
        assertTrue(ia.autoInstall());
        assertEquals("folder", ia.outputType());

        MenuResourcePack nexoZip =
                MenuResourcePack.parse(
                        MenuConfigParser.yaml(
                                "Provider: Nexo\nOutputPath: Nexo/pack/external_packs/dialogmenu\nOutputType: zip\nRequireLoaded: false\n",
                                "rp"));
        assertEquals("nexo", nexoZip.provider());
        assertEquals("zip", nexoZip.outputType());
        assertEquals("Nexo/pack/external_packs/dialogmenu", nexoZip.outputPath());

        assertThrows(
                IllegalArgumentException.class,
                () ->
                        MenuResourcePack.parse(
                                MenuConfigParser.yaml(
                                        "Provider: Auto\nOutputPath: ../escape\n", "rp")));

        // Build a synthetic pack archive containing base 26.3 shader and overlay_26_4 shader
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(raw)) {
            writeEntry(
                    zip,
                    "pack.mcmeta",
                    "{\"pack\":{\"min_format\":[97,1],\"max_format\":[104,0]}}");
            writeEntry(zip, "assets/minecraft/shaders/core/text.vsh", "// 26.3 base shader");
            writeEntry(
                    zip,
                    "overlay_26_4/assets/minecraft/shaders/core/text.vsh",
                    "// 26.4 overlay shader");
        }
        Path plugins = temp.resolve("plugins");
        Path dmData = plugins.resolve("DialogMenu");
        Path ceData = plugins.resolve("CraftEngine");
        Files.createDirectories(dmData);
        Files.createDirectories(ceData.resolve("resources"));

        BundledResourcePack installer = new BundledResourcePack(dmData, raw.toByteArray());
        AvailableResourceProvider ce =
                new AvailableResourceProvider(ResourcePackProvider.CRAFT_ENGINE, ceData);
        MenuResourcePack ceConfig =
                MenuResourcePack.parse(
                        MenuConfigParser.yaml(
                                "Provider: CraftEngine\nRequireLoaded: false\n", "rp"));

        installer.install(ceConfig, List.of(ce), "26.4");
        Path installedShader =
                ceData.resolve(
                        "resources/dialogmenu/resourcepack/assets/minecraft/shaders/core/text.vsh");
        assertEquals(
                "// 26.4 overlay shader",
                Files.readString(installedShader, StandardCharsets.UTF_8));
        assertFalse(Files.exists(ceData.resolve("resources/dialogmenu/resourcepack/overlay_26_4")));

        installer.install(ceConfig, List.of(ce), "26.3");
        assertEquals(
                "// 26.3 base shader", Files.readString(installedShader, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("FullscreenPackSettings defaults to unified pack when pack-url is empty")
    void fullscreenSettingsDefaultsToUnifiedPack() {
        FullscreenPackSettings defaultCfg =
                FullscreenPackSettings.parse(
                        "pack-bind: 0.0.0.0\npack-port: 22335\npack-url: ''\n");
        assertTrue(defaultCfg.useUnifiedPack());
        FullscreenPackSettings standalone =
                FullscreenPackSettings.parse(
                        "pack-bind: 0.0.0.0\npack-port: 22335\npack-url: 'https://pack.example.com'\n");
        assertFalse(standalone.useUnifiedPack());
        FullscreenPackSettings explicitUnified =
                FullscreenPackSettings.parse(
                        "use-unified-pack: true\npack-bind: 0.0.0.0\npack-port: 22335\npack-url: 'https://pack.example.com'\n");
        assertTrue(explicitUnified.useUnifiedPack());
    }

    @Test
    @DisplayName("Hot-path space cache and linear text wrap/fit produce exact cached results")
    void hotPathCachesAndLinearTextHelpersWork() {
        assertSame(DialogCanvas.space(0), DialogCanvas.space(0));
        assertSame(DialogCanvas.space(-512), DialogCanvas.space(-512));
        assertSame(DialogCanvas.space(512), DialogCanvas.space(512));
        List<String> wrapped = TemplateRenderer.wrap("测试一段需要换行的中文任务说明文字", 60, 8, false);
        assertTrue(wrapped.size() >= 2);
        String fitted = DialogCanvas.fit("测试一段需要截断的中文文字", 40, 8, false);
        assertTrue(DialogCanvas.textWidth(fitted, 8, false) <= 40);
    }

    private static void writeEntry(ZipOutputStream zip, String name, String content)
            throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
