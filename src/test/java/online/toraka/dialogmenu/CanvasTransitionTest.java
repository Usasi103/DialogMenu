package online.toraka.dialogmenu;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;

class CanvasTransitionTest {
    private static final CanvasTransition DEFAULT = new CanvasTransition(1, 4, 3, 6);
    private static final Key BOUNDS = Key.key("dialogmenu_settings:native_bounds");

    private static MenuCatalog catalog() {
        Map<String, String> sources = new LinkedHashMap<>();
        for (String id : CatalogRepository.defaults())
            sources.put(id, MenuRepository.resource("catalog/menus/" + id + ".yml"));
        return MenuCatalogParser.parse("Version: 3\nDefaultMenu: demo-transition\n", sources);
    }

    private static DialogCanvas render(DialogTemplate template) {
        return TemplateRenderer.render(
                template,
                template.values(Map.of()),
                it -> it,
                id -> DialogClicks.custom(Key.key("test", id)));
    }

    private static List<TextComponent> moving(Component built) {
        return NativeMenuFontTest.leaves(built).stream()
                .filter(c -> c.color() != null && (c.color().value() & 0xFF) == 216)
                .toList();
    }

    @Test
    void groupsEnterInOrderAndLeaveInReverse() {
        var start = DEFAULT.state(0, CanvasTransition.Direction.ENTER, 0, 4);
        assertEquals(new CanvasTransition.State(-6, 0, false), start);
        assertFalse(start.visible());
        assertEquals(
                new CanvasTransition.State(-3, 128, false),
                DEFAULT.state(0, CanvasTransition.Direction.ENTER, 2, 4));
        assertTrue(DEFAULT.state(0, CanvasTransition.Direction.ENTER, 4, 4).settled());
        // Group 2 starts two ticks later than group 0.
        assertFalse(DEFAULT.state(2, CanvasTransition.Direction.ENTER, 2, 4).visible());
        assertTrue(DEFAULT.state(2, CanvasTransition.Direction.ENTER, 6, 4).settled());
        assertEquals(8, DEFAULT.duration(CanvasTransition.Direction.ENTER, 4));

        // On exit the last group leaves first and keeps sliding to the right.
        assertTrue(DEFAULT.state(0, CanvasTransition.Direction.EXIT, 0, 4).settled());
        var leaving = DEFAULT.state(4, CanvasTransition.Direction.EXIT, 3, 4);
        assertEquals(new CanvasTransition.State(6, 0, false), leaving);
        assertTrue(DEFAULT.state(0, CanvasTransition.Direction.EXIT, 4, 4).settled());
        assertFalse(DEFAULT.state(0, CanvasTransition.Direction.EXIT, 7, 4).visible());
        assertEquals(7, DEFAULT.duration(CanvasTransition.Direction.EXIT, 4));
    }

    @Test
    void stateColourEncodesOffsetAndOpacityForBand300() {
        var state = new CanvasTransition.State(-3, 128, false);
        assertEquals(125 << 16 | 128 << 8 | 216, state.color());
        assertEquals(128 + 32, new CanvasTransition.State(32, 255, false).color() >> 16);
        assertEquals(128 - 32, new CanvasTransition.State(-32, 255, false).color() >> 16);
    }

    @Test
    void invalidTimingIsRejected() {
        for (int[] v :
                new int[][] {
                    {-1, 4, 3, 6},
                    {21, 4, 3, 6},
                    {1, 0, 3, 6},
                    {1, 41, 3, 6},
                    {1, 4, 0, 6},
                    {1, 4, 3, -1},
                    {1, 4, 3, 33}
                })
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new CanvasTransition(v[0], v[1], v[2], v[3]));
    }

    @Test
    void settledFrameIsIdenticalToStaticCanvas() {
        var template = catalog().templates().get("demo-transition/main");
        assertNotNull(template.transition());
        Component still = render(template).build();
        DialogCanvas canvas = render(template);
        canvas.transition(
                DEFAULT,
                CanvasTransition.Direction.ENTER,
                DEFAULT.duration(CanvasTransition.Direction.ENTER, canvas.lastGroup()));
        assertEquals(still, canvas.build());
        DialogCanvas leaving = render(template);
        leaving.transition(DEFAULT, CanvasTransition.Direction.EXIT, 0);
        assertEquals(still, leaving.build());
    }

    @Test
    void firstFrameHidesEverythingButKeepsClickRegions() {
        var template = catalog().templates().get("demo-transition/main");
        DialogCanvas still = render(template);
        DialogCanvas canvas = render(template);
        canvas.transition(DEFAULT, CanvasTransition.Direction.ENTER, 0);
        Component built = canvas.build();
        assertEquals(still.hits(), canvas.hits());
        assertTrue(moving(built).isEmpty());
        assertFalse(NativeMenuFontTest.visible(built).contains("画布"));
        assertTrue(
                NativeMenuFontTest.leaves(built).stream()
                        .anyMatch(c -> BOUNDS.equals(c.font()) && c.clickEvent() != null));
        assertTrue(
                NativeMenuFontTest.leaves(built).stream()
                        .noneMatch(c -> DialogCanvas.TRANSITION_FONT.equals(c.font())));
    }

    @Test
    void movingSpritesUseTheTransitionFontAndOnlySettledTextIsDrawn() {
        var template = catalog().templates().get("demo-transition/main");
        assertEquals(4, render(template).lastGroup());
        DialogCanvas canvas = render(template);
        canvas.transition(DEFAULT, CanvasTransition.Direction.ENTER, 5);
        Component built = canvas.build();
        // Tick 5: groups 0 and 1 settled, 2 at 0.75, 3 at 0.5, 4 at 0.25.
        String visible = NativeMenuFontTest.visible(built);
        assertTrue(visible.contains("画布"), visible);
        assertFalse(visible.contains("元素按分组"), visible);
        List<TextComponent> moving = moving(built);
        assertFalse(moving.isEmpty());
        assertTrue(
                moving.stream()
                        .allMatch(
                                c -> {
                                    int alpha = c.color().value() >> 8 & 0xFF;
                                    return alpha > 0 && alpha < 255;
                                }));
        assertTrue(
                moving.stream()
                        .anyMatch(
                                c ->
                                        c.color()
                                                .equals(
                                                        TextColor.color(
                                                                new CanvasTransition.State(
                                                                                -3, 128, false)
                                                                        .color()))));
        long shifts =
                NativeMenuFontTest.leaves(built).stream()
                        .filter(c -> DialogCanvas.TRANSITION_FONT.equals(c.font()))
                        .count();
        assertEquals(0, shifts % 2, "every shifted sprite moves out and back");
        assertTrue(shifts > 0);
    }

    @Test
    void pagesInheritTheRootTransitionAndKeepTheirOwnGroups() {
        var catalog = catalog();
        var detail = catalog.templates().get("demo-transition/detail");
        assertEquals(3, detail.group("back"));
        assertEquals(0, detail.group("title"));
        assertEquals(DEFAULT, detail.transition().resolve(new CanvasTransition(2, 2, 2, 2)));
        assertNull(catalog.templates().get("demo-boss/intro").transition());
    }

    private static String page(String transition, String group) {
        return "MenuType: dialog\nVersion: 1\n"
                + transition
                + "Canvas: {Background: none}\nElements:\n  title:\n    Position: [0, 0]\n    Text: \"a\"\n"
                + group;
    }

    @Test
    void parserValidatesTransitionAndGroups() {
        var none = TemplateParser.parse("p", page("Transition: {Type: none}\n", ""));
        assertNull(none.transition());
        var partial = TemplateParser.parse("p", page("Transition: {Enter: 8}\n", "    Group: 2\n"));
        assertEquals(8, partial.transition().resolve(DEFAULT).enter());
        assertEquals(6, partial.transition().resolve(DEFAULT).distance());
        assertEquals(2, partial.group("title"));
        for (String bad :
                List.of(
                        page("", "    Group: 1\n"),
                        page("Transition: {Type: slide}\n", ""),
                        page("Transition: {Stagger: 21}\n", ""),
                        page("Transition: {Enter: 0}\n", ""),
                        page("Transition: {Distance: 33}\n", ""),
                        page("Transition: {Speed: 1}\n", ""),
                        page("Transition: 4\n", ""),
                        page("Transition: {}\n", "    Group: 16\n")))
            assertThrows(RuntimeException.class, () -> TemplateParser.parse("p", bad), bad);
    }

    @Test
    void animationSettingsCarryTransitionDefaults() {
        var bundled = AnimationSettings.defaults();
        assertTrue(bundled.transitionEnabled());
        assertEquals(DEFAULT, bundled.transition());
        var custom =
                AnimationSettings.parse(
                        "transition: {enabled: false, stagger: 2, enter: 6, exit: 5, distance: 10}");
        assertFalse(custom.transitionEnabled());
        assertEquals(new CanvasTransition(2, 6, 5, 10), custom.transition());
        for (String bad :
                List.of(
                        "transition: {enabled: 1}",
                        "transition: {enter: 1.5}",
                        "transition: {exit: 0}",
                        "transition: {distance: 40}",
                        "transition: {speed: 1}",
                        "transition: 3"))
            assertThrows(IllegalArgumentException.class, () -> AnimationSettings.parse(bad), bad);
    }
}
