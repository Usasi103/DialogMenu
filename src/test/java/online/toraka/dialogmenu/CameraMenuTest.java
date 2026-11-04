package online.toraka.dialogmenu;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import net.kyori.adventure.key.Key;
import org.junit.jupiter.api.Test;

class CameraMenuTest {
    private static MenuCatalog catalog() {
        Map<String, String> sources = new LinkedHashMap<>();
        for (String id : CatalogRepository.defaults())
            sources.put(id, MenuRepository.resource("catalog/menus/" + id + ".yml"));
        return MenuCatalogParser.parse("Version: 3\nDefaultMenu: demo-camera\n", sources);
    }

    @Test
    void texturedExamplesKeepCameraAndExposeSelectedMaterialClickActions() {
        var catalog = catalog();
        for (String menu : List.of("demo-camera", "demo-camera-path")) {
            var template = catalog.templates().get(menu + "/main");
            assertEquals(552, template.width());
            assertEquals(32, template.rows());
            assertTrue(template.hideFocus());
            for (String material : template.variables().get("material")) {
                var values = template.values(Map.of("material", material));
                var actions = new LinkedHashSet<String>();
                var canvas =
                        TemplateRenderer.render(
                                template,
                                values,
                                it -> it,
                                id -> {
                                    actions.add(id);
                                    return DialogClicks.custom(Key.key("test", id));
                                });
                var built = canvas.build();
                assertEquals(
                        1,
                        actions.stream()
                                .filter(
                                        id ->
                                                id.startsWith("material_")
                                                        && id.endsWith("_selected"))
                                .count());
                assertTrue(
                        actions.containsAll(
                                List.of(
                                        "tab_info",
                                        "tab_upgrade",
                                        "tab_appearance",
                                        "apply",
                                        "discard",
                                        "reset",
                                        "close")));
                assertFalse(actions.stream().anyMatch(id -> id.startsWith("background_")));
                assertTrue(canvas.hits().stream().allMatch(hit -> hit.row() + hit.rows() <= 32));
                assertTrue(
                        NativeMenuFontTest.leaves(built).stream()
                                .anyMatch(
                                        c ->
                                                Key.key("dialogmenu_dialogue:camera")
                                                                .equals(c.font())
                                                        && c.clickEvent() != null));
            }
            var second = catalog.templates().get(menu + "/info");
            assertEquals("cherry", second.values(Map.of("material", "cherry")).get("material"));
        }
    }

    @Test
    void framelessTallGeometryRemainsOptInAndBounded() {
        String source =
                "MenuType: dialog\nVersion: 1\nCanvas: {Width: 552, Rows: 32, Background: none, HideFocusOutline: true}\nElements:\n  close:\n    Type: sprite\n    Position: [400, 30]\n    Width: 18\n    Rows: 2\n    Font: dialogmenu_dialogue:camera\n    Glyph: x\n    Actions: [close]\n";
        assertTrue(TemplateParser.parse("tall", source).hideFocus());
        assertThrows(
                IllegalArgumentException.class,
                () -> TemplateParser.parse("tall", source.replace("Width: 552", "Width: 551")));
        assertThrows(
                IllegalArgumentException.class,
                () -> TemplateParser.parse("tall", source.replace("Rows: 32", "Rows: 31")));
        assertThrows(
                IllegalArgumentException.class,
                () -> TemplateParser.parse("tall", source.replace("[400, 30]", "[400, 31]")));
    }
}
