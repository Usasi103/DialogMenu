package online.toraka.dialogmenu;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CameraSettingsTest {
    private static final CameraSettings.Point ANCHOR = new CameraSettings.Point(100, 70, -100);

    private static CameraSettings parse(String fields) {
        return CameraSettings.parse(
                MenuConfigParser.yaml("Camera:\n" + fields, "camera.yml"), "camera.yml");
    }

    private static Map<String, String> sources(String id, String source) {
        var sources = new java.util.LinkedHashMap<String, String>();
        for (String name : CatalogRepository.defaults())
            sources.put(name, MenuRepository.resource("catalog/menus/" + name + ".yml"));
        sources.put(id, source);
        return sources;
    }

    @Test
    void absentCameraAndExplicitNonePreserveNormalMenus() {
        assertSame(CameraSettings.NONE, CameraSettings.parse(MenuConfigParser.yaml("", "x"), "x"));
        assertSame(CameraSettings.NONE, parse("  Mode: none\n"));
    }

    @Test
    void orbitFacesCentreAndReturnsToStart() {
        var camera = parse("  Mode: orbit\n  Duration: 20\n  Radius: 6\n  Height: 3\n");
        var first = camera.at(ANCHOR, 0);
        assertEquals(new CameraSettings.Point(106, 73, -100), first.position());
        assertEquals(90, first.yaw(), 0.001);
        assertEquals(Math.toDegrees(Math.atan2(3, 6)), first.pitch(), 0.001);
        var quarter = camera.at(ANCHOR, 5);
        assertEquals(100, quarter.position().x(), 0.001);
        assertEquals(-94, quarter.position().z(), 0.001);
        assertEquals(180, quarter.yaw(), 0.001);
        assertEquals(first, camera.at(ANCHOR, 20));
        assertEquals(first, camera.at(ANCHOR, -1));
        assertTrue(camera.within(ANCHOR, 64));
        assertFalse(camera.within(ANCHOR, 6));
    }

    @Test
    void routeInterpolatesYawOverShortestArcAndHoldsNonLoopEndpoint() {
        var camera =
                parse(
                        "  Mode: path\n  Loop: false\n  Duration: 10\n  Points: [[0, 0, 0, 170, 0], [10, 10, 0, -170, 20]]\n");
        var middle = camera.at(ANCHOR, 5);
        assertEquals(new CameraSettings.Point(105, 75, -100), middle.position());
        assertEquals(180, middle.yaw(), 0.001);
        assertEquals(10, middle.pitch(), 0.001);
        assertEquals(camera.at(ANCHOR, 10), camera.at(ANCHOR, 100));
        assertEquals(new CameraSettings.Point(110, 80, -100), camera.at(ANCHOR, 10).position());
    }

    @Test
    void loopIncludesReturnSegmentAndAbsoluteCoordinatesIgnoreAnchor() {
        var camera =
                parse(
                        "  Mode: path\n  Relative: false\n  Duration: 10\n  Points: [[100, 70, -100, 0, 0], [110, 70, -100, 90, 0]]\n");
        assertEquals(new CameraSettings.Point(105, 70, -100), camera.at(ANCHOR, 7.5).position());
        assertEquals(camera.at(ANCHOR, 0), camera.at(ANCHOR, 10));
        assertTrue(camera.within(ANCHOR, 64));
        assertFalse(camera.within(new CameraSettings.Point(0, 0, 0), 64));
    }

    @Test
    void rejectsMalformedAndModeInapplicableSettings() {
        for (String invalid :
                List.of(
                        "  Mode: free\n",
                        "  Mode: none\n  Radius: 6\n",
                        "  Mode: orbit\n  Relative: 'true'\n",
                        "  Mode: orbit\n  Loop: 1\n",
                        "  Mode: orbit\n  Duration: .nan\n",
                        "  Mode: orbit\n  Duration: 0\n",
                        "  Mode: orbit\n  Radius: 49\n",
                        "  Mode: orbit\n  Center: [0, 0]\n",
                        "  Mode: orbit\n  Points: []\n",
                        "  Mode: path\n  Points: [[0, 0, 0, 0, 0]]\n",
                        "  Mode: path\n  Points: [[0, 0, 0, 0], [1, 2, 3, 0, 0]]\n",
                        "  Mode: path\n  Points: [[0, 0, 0, 0, 91], [1, 2, 3, 0, 0]]\n")) {
            assertThrows(IllegalArgumentException.class, () -> parse(invalid), invalid);
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraSettings.parse(MenuConfigParser.yaml("Camera: true", "x"), "x"));
    }

    @Test
    void catalogAcceptsRootCameraForAllDialogLayoutsButRejectsPageAndFullscreenCamera() {
        for (String id : List.of("demo-settings", "demo-dialogue", "demo-quests")) {
            String source =
                    MenuRepository.resource("catalog/menus/" + id + ".yml")
                            + "\nCamera: {Mode: orbit}\n";
            var catalog =
                    MenuCatalogParser.parse(
                            "Version: 3\nDefaultMenu: " + id + "\n", sources(id, source));
            assertEquals("orbit", catalog.menus().get(id).camera().mode());
        }
        String canvas = MenuRepository.resource("catalog/menus/demo-camera.yml");
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        MenuCatalogParser.parse(
                                "Version: 3\nDefaultMenu: sample\n",
                                Map.of(
                                        "sample",
                                        canvas.replace(
                                                "  main:\n",
                                                "  main:\n    Camera: {Mode: orbit}\n"))));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        MenuCatalogParser.parse(
                                "Version: 3\nDefaultMenu: sample\n",
                                Map.of(
                                        "sample",
                                        "MenuType: fullscreen\nPreset: diagnostic\nCamera: {Mode: orbit}\n")));
    }
}
