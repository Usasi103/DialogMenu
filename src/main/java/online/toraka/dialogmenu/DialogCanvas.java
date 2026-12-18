package online.toraka.dialogmenu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;

/** Whole sprites share an origin with the nine-pixel click grid. */
public final class DialogCanvas {

    public static final int WIDTH = 450;
    public static final int ROWS = 29;
    // PlainMessageHandler builds FocusableTextWidget with 4px padding on
    // EACH side. Its maxWidth includes that padding; text receives less.
    public static final int BODY_PADDING = 4;
    public static final int WRAP_SLACK = 2;
    // Keep slack in the measured line itself: updateHeight() wraps again at
    // the measured content width, not at the requested widget width.
    public static final int LINE_WIDTH = WIDTH + WRAP_SLACK;
    public static final int BODY_WIDTH = LINE_WIDTH + BODY_PADDING * 2;
    // Opt-in geometry used by the scoped GUI shader. Ordinary dialogs retain
    // their native width. Keep in sync with the resource-pack selector.
    public static final int FRAMELESS_BODY_WIDTH = BODY_WIDTH + 14;
    public static final Key FONT = Key.key("dialogmenu_settings:ui");
    public static final Key SWITCH_FONT = Key.key("dialogmenu_settings:switches");
    public static final Key LABEL_FONT = Key.key("dialogmenu_settings:labels");
    public static final Key BUTTON_LABEL_FONT = Key.key("dialogmenu_settings:button_labels");

    public static final Skin PANEL_TOP = new Skin(0xE000, 336, 9);
    public static final Skin PANEL_BOTTOM = new Skin(0xE020, 336, 14);
    public static final Skin NAV = new Skin(0xE040, 102, 2);
    public static final Skin SELECTED_NAV = new Skin(0xE050, 102, 2);
    public static final Skin CONTROL = new Skin(0xE060, 114, 2);
    public static final Skin SELECTED_CONTROL = new Skin(0xE070, 114, 2);
    public static final Skin SEARCH = new Skin(0xE080, 102, 2);
    public static final Skin SEARCH_ICON = new Skin(0xE096, 16, 2);
    public static final Skin PANEL_ACTION = new Skin(0xE097, 16, 2);
    public static final Skin DROPDOWN_DOWN = new Skin(0xE098, 16, 2);
    public static final Skin DROPDOWN_UP = new Skin(0xE099, 16, 2);

    /** Non-empty {@code slices} replace the glyph columns, e.g. a button stretched to a width. */
    public record Skin(
            int glyph,
            int width,
            int rows,
            Key font,
            List<Integer> advances,
            int columns,
            List<Slice> slices) {

        public Skin(int glyph, int width, int rows) {
            this(glyph, width, rows, FONT, Collections.emptyList());
        }

        public Skin(int glyph, int width, int rows, Key font, List<Integer> advances) {
            this(glyph, width, rows, font, advances, width > 256 ? 2 : 1);
        }

        public Skin(int glyph, int width, int rows, Key font, List<Integer> advances, int columns) {
            this(glyph, width, rows, font, advances, columns, Collections.emptyList());
        }

        /** {@code copy(glyph = glyph)}. */
        public Skin withGlyph(int value) {
            return new Skin(value, width, rows, font, advances, columns, slices);
        }

        /** {@code copy(glyph = glyph, font = font, advances = advances)}. */
        public Skin withLook(int value, Key look, List<Integer> glyphAdvances) {
            return new Skin(value, width, rows, look, glyphAdvances, columns, slices);
        }

        /** {@code copy(width = width, slices = slices)}. */
        public Skin withSlices(int value, List<Slice> pieces) {
            return new Skin(glyph, value, rows, font, advances, columns, pieces);
        }
    }

    /** One glyph of a sprite: code point, painted cell width and measured bitmap advance. */
    public record Slice(int glyph, int width, int advance) {}

    private record Sprite(
            int x,
            int row,
            Skin skin,
            String action,
            Component tooltip,
            AnimationPreset preset,
            double progress,
            int group) {}

    /** Shifts a moving sprite onto position band 300 (300 * 16384); the GUI shader moves it back. */
    public static final Key TRANSITION_FONT = Key.key("dialogmenu_settings:transition");

    private static final Key BOUNDS_FONT = Key.key("dialogmenu_settings:native_bounds");
    private static final Component TRANSITION_ENTER =
            Component.text("\uE000").font(TRANSITION_FONT);
    private static final Component TRANSITION_EXIT = Component.text("\uE001").font(TRANSITION_FONT);
    private static final Component ANIM_BOUNDS_GLYPH = Component.text("\uF124").font(BOUNDS_FONT);

    /** Invisible square bounds glyphs of {@code native_bounds}: one, two, three and four rows. */
    private record Bounds(String glyph, int size, int advance, Component component) {
        Bounds(String glyph, int size, int advance) {
            this(glyph, size, advance, Component.text(glyph).font(BOUNDS_FONT));
        }
    }

    private static final List<Bounds> BOUNDS =
            List.of(
                    new Bounds("\uF100", 9, 10),
                    new Bounds("\uF10C", 18, 19),
                    new Bounds("\uF118", 27, 28),
                    new Bounds("\uF124", 36, 37));

    /** Applies fixed-start, speed-scaled timing to a bitmap sprite. Time is in seconds. */
    public void animatedSprite(
            int x,
            int row,
            Skin skin,
            AnimationPreset preset,
            AnimationTiming timing,
            double elapsedSeconds,
            String action) {
        animatedSprite(x, row, skin, preset, timing.progress(elapsedSeconds), action);
    }

    private record Label(
            float x,
            int row,
            MeasuredText text,
            int color,
            String action,
            boolean raised,
            int textSize,
            boolean bold,
            int group) {

        /** {@code copy(x = x, text = text)}. */
        Label moved(float at, MeasuredText replacement) {
            return new Label(at, row, replacement, color, action, raised, textSize, bold, group);
        }
    }

    public record Hit(int x, int row, int width, int rows, String action, Component tooltip) {
        public Hit(int x, int row, int width, int rows, String action) {
            this(x, row, width, rows, action, null);
        }
    }

    private final MenuTheme theme;
    private final int width;
    private final int rows;
    private final Key labelFont;
    private final Key buttonLabelFont;
    private final RichMenuText richText;
    private final Function<String, ClickEvent> click;

    private final List<Sprite> sprites = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Component> tooltips = new HashMap<>();

    private int group;
    private CanvasTransition transition;
    private CanvasTransition.Direction direction = CanvasTransition.Direction.ENTER;
    private int tick;

    /** Elements added after this call belong to transition group {@code value} (0–15). */
    public void group(int value) {
        Kt.require(
                value >= 0 && value <= CanvasTransition.MAX_GROUP, () -> "转场分组需要 0–15，当前 " + value);
        group = value;
    }

    /**
     * The next {@link #build()} draws {@code at} ticks into a fade-and-slide transition. {@code
     * null} draws every group settled, byte-identical to a canvas that never used groups. Click
     * regions always stay at their final positions.
     */
    public void transition(CanvasTransition value, CanvasTransition.Direction way, int at) {
        Kt.require(value == null || way != null && at >= 0);
        transition = value;
        direction = way != null ? way : CanvasTransition.Direction.ENTER;
        tick = at;
    }

    /** The highest group of any transition-capable element; exits start with this group. */
    public int lastGroup() {
        int last = 0;
        for (Sprite sprite : sprites) {
            if (sprite.preset() == null) last = Math.max(last, sprite.group());
        }
        for (Label label : labels) last = Math.max(last, label.group());
        return last;
    }

    /** Null when the element draws normally: no transition, or an icon with its own preset. */
    private CanvasTransition.State motion(int elementGroup, AnimationPreset preset, int last) {
        if (transition == null || preset != null) return null;
        return transition.state(elementGroup, direction, tick, last);
    }

    /** The click grid, glyph and label share the same tooltip. */
    public void tooltip(String action, Component text) {
        tooltips.put(action, text);
    }

    /** Adds a hover-only tooltip region without any click action. */
    public void hover(int x, int row, int width, int rows, Component tooltip) {
        if (tooltip != null) {
            hits.add(new Hit(x, row, width, rows, null, tooltip));
        }
    }

    private Component interactive(Component component, String action) {
        return interactive(component, action, null);
    }

    private Component interactive(Component component, String action, Component directTooltip) {
        Component result = action != null ? component.clickEvent(click.apply(action)) : component;
        Component tooltip =
                directTooltip != null
                        ? directTooltip
                        : (action != null ? tooltips.get(action) : null);
        return tooltip == null ? result : result.hoverEvent(HoverEvent.showText(tooltip));
    }

    public DialogCanvas(
            MenuTheme theme,
            int width,
            int rows,
            Key labelFont,
            Key buttonLabelFont,
            RichMenuText richText,
            Function<String, ClickEvent> click) {
        this.theme = theme;
        this.width = width;
        this.rows = rows;
        this.labelFont = labelFont;
        this.buttonLabelFont = buttonLabelFont;
        this.richText = richText;
        this.click = click;
    }

    /** Kotlin defaults: settings geometry and fonts, plain text. */
    public DialogCanvas(MenuTheme theme, Function<String, ClickEvent> click) {
        this(theme, new RichMenuText(), click);
    }

    /** Kotlin defaults: settings geometry and fonts. */
    public DialogCanvas(
            MenuTheme theme, RichMenuText richText, Function<String, ClickEvent> click) {
        this(theme, WIDTH, ROWS, LABEL_FONT, BUTTON_LABEL_FONT, richText, click);
    }

    /** Kotlin defaults: dark settings canvas. */
    public DialogCanvas(Function<String, ClickEvent> click) {
        this(MenuTheme.DARK, click);
    }

    public List<Hit> hits() {
        return hits;
    }

    public void sprite(int x, int row, Skin skin) {
        sprite(x, row, skin, null);
    }

    public void sprite(int x, int row, Skin skin, String action) {
        sprite(x, row, skin, action, null);
    }

    public void sprite(int x, int row, Skin skin, String action, Component tooltip) {
        sprites.add(new Sprite(x, row, theme.skin(skin), action, tooltip, null, 1, group));
        if (action != null || tooltip != null) {
            hits.add(new Hit(x, row, skin.width(), skin.rows(), action, tooltip));
        }
    }

    /**
     * Paints one 36px square bitmap glyph using the shared GUI animation shader. The caller
     * supplies progress and owns playback/cancellation. Click cells stay fixed during motion.
     * The skin's font must also define E000/E001 space advances -3145728/+3145728.
     */
    public void animatedSprite(
            int x, int row, Skin skin, AnimationPreset preset, double progress, String action) {
        if (skin.width() != 36 || skin.columns() != 1 || !skin.slices().isEmpty())
            throw new IllegalArgumentException("Animated icons require one 36px square glyph");
        if (preset == null) throw new IllegalArgumentException("Animation preset is required");
        if (!preset.frame(progress).visible()) return;
        sprites.add(new Sprite(x, row, skin, action, null, preset, progress, group));
        if (action != null) hits.add(new Hit(x - 22, row, 80, 6, action));
    }

    public void text(int x, int row, String text) {
        text(x, row, text, null, null, false, 8, false);
    }

    /** A null {@code color} is the theme's text colour (the Kotlin default). */
    public void text(
            int x,
            int row,
            String text,
            Integer color,
            String action,
            boolean raised,
            int textSize,
            boolean bold) {
        text(x, row, prepare(text, textSize, bold, raised), color, action, raised, textSize, bold);
    }

    public MeasuredText prepare(String text) {
        return prepare(text, 8, false, false);
    }

    public MeasuredText prepare(String text, int textSize) {
        return prepare(text, textSize, false, false);
    }

    public MeasuredText prepare(String text, int textSize, boolean bold) {
        return prepare(text, textSize, bold, false);
    }

    public MeasuredText prepare(String text, int textSize, boolean bold, boolean raised) {
        return richText.measure(
                text,
                textSize != 8
                        ? TitleFont.font(textSize, raised)
                        : raised ? buttonLabelFont : labelFont,
                textSize,
                bold);
    }

    public void text(int x, int row, MeasuredText text) {
        text(x, row, text, null, null, false, 8, false);
    }

    public void text(int x, int row, MeasuredText text, Integer color) {
        text(x, row, text, color, null, false, 8, false);
    }

    /** A null {@code color} is the theme's text colour (the Kotlin default). */
    public void text(
            int x,
            int row,
            MeasuredText text,
            Integer color,
            String action,
            boolean raised,
            int textSize,
            boolean bold) {
        labels.add(
                new Label(
                        (float) x,
                        row,
                        text,
                        color != null ? color : theme.text(),
                        action,
                        raised,
                        textSize,
                        bold,
                        group));
    }

    public void button(int x, int row, Skin skin, String label, String action) {
        button(x, row, skin, label, action, 6, 8, false);
    }

    public void button(
            int x,
            int row,
            Skin skin,
            String label,
            String action,
            int rightInset,
            int textSize,
            boolean bold) {
        // Keep the click event on the visual glyphs and label as well as on the
        // invisible hit grid.  Some clients resolve a Dialog body's hit style
        // from the painted glyph instead of the preceding spacing component.
        // Having both representations makes the whole visible button reliable.
        sprite(x, row, skin, action);
        int inset = skin.equals(NAV) || skin.equals(SELECTED_NAV) || skin.equals(SEARCH) ? 24 : 6;
        labels.add(
                new Label(
                        (float) (x + inset),
                        row + (textSize == 8 ? 1 : 0),
                        prepare(label, textSize, bold, true).fit(skin.width() - inset - rightInset),
                        0xF0F0F0,
                        action,
                        true,
                        textSize,
                        bold,
                        group));
    }

    /** The status and both switch halves share the existing toggle action. */
    public void toggleSwitch(int x, int row, Boolean on, String valueLabel, String action) {
        toggleSwitch(x, row, on, valueLabel, action, 8, false);
    }

    public void toggleSwitch(
            int x,
            int row,
            Boolean on,
            String valueLabel,
            String action,
            int textSize,
            boolean bold) {
        int switchX = x + 78;
        MeasuredText label = prepare(valueLabel, textSize, bold, true).fit(72);
        int labelX = switchX - 6 - label.width();
        int state;
        if (on == null) {
            state = 2;
        } else if (on) {
            state = 0;
        } else {
            state = 1;
        }
        int glyph = 0xE700 + state + (theme == MenuTheme.LIGHT ? 3 : 0);
        sprite(switchX, row, new Skin(glyph, 36, 2, SWITCH_FONT, Kt.listOf(37)), action);
        hits.add(new Hit(labelX, row, switchX - labelX, 2, action));
        text(
                labelX,
                row + (textSize == 8 ? 1 : 0),
                label,
                theme.muted(),
                action,
                true,
                textSize,
                bold);
    }

    /** Clip covered text before painting a popup, including labels on the next text row. */
    public void coverLabels(int x, int row, int width, int rows) {
        List<Sprite> covered = new ArrayList<>();
        for (Sprite sprite : sprites) {
            if (sprite.action() != null
                    && sprite.x() < x + width
                    && x < sprite.x() + sprite.skin().width()
                    && sprite.row() < row + rows
                    && row < sprite.row() + sprite.skin().rows()) {
                covered.add(sprite);
            }
        }
        // A control starting on a later text row must not repaint over the popup.
        // Remove its visual and input regions together until the list collapses.
        sprites.removeAll(new HashSet<>(covered));
        hits.removeIf(
                hit ->
                        hit.x() < x + width
                                && x < hit.x() + hit.width()
                                && hit.row() < row + rows
                                && row < hit.row() + hit.rows());
        labels.removeIf(
                label -> {
                    for (Sprite sprite : covered) {
                        if (java.util.Objects.equals(label.action(), sprite.action())
                                && (label.x() >= sprite.x()
                                        && label.x() < sprite.x() + sprite.skin().width())
                                && label.row() >= sprite.row()
                                && label.row() < sprite.row() + sprite.skin().rows()) {
                            return true;
                        }
                    }
                    return false;
                });
        List<Label> clipped = new ArrayList<>();
        for (Label label : labels) {
            if (!(label.row() >= row && label.row() < row + rows)) {
                clipped.add(label);
                continue;
            }
            float cursor = label.x();
            float start = cursor;
            List<MeasuredGlyph> run = new ArrayList<>();
            for (MeasuredGlyph glyph : label.text().glyphs()) {
                float advance = glyph.advance();
                if (cursor + advance <= x || cursor >= x + width) {
                    if (run.isEmpty()) {
                        start = cursor;
                    }
                    run.add(glyph);
                } else if (!run.isEmpty()) {
                    clipped.add(label.moved(start, new MeasuredText(run)));
                    run = new ArrayList<>();
                }
                cursor += advance;
            }
            if (!run.isEmpty()) {
                clipped.add(label.moved(start, new MeasuredText(run)));
            }
        }
        labels.clear();
        labels.addAll(clipped);
    }

    @SuppressWarnings("unchecked")
    public Component build() {
        TextComponent.Builder result = Component.text();
        int lineWidth = width + WRAP_SLACK;
        int last = transition != null ? lastGroup() : 0;

        // Pre-bucket elements by row once so build() runs in O(rows + elements) instead of
        // scanning every sprite, label and hit on every row.
        List<Hit>[] hitsByRow = new List[rows];
        for (int i = 0, n = hits.size(); i < n; i++) {
            Hit hit = hits.get(i);
            int r0 = Math.max(0, hit.row());
            int r1 = Math.min(rows, hit.row() + hit.rows());
            for (int r = r0; r < r1; r++) {
                if (hitsByRow[r] == null) hitsByRow[r] = new ArrayList<>(4);
                hitsByRow[r].add(hit);
            }
        }
        List<Sprite>[] spritesByRow = new List[rows];
        List<Sprite> animatedSprites = null;
        List<Sprite> movingSprites = null;
        for (int i = 0, n = sprites.size(); i < n; i++) {
            Sprite sprite = sprites.get(i);
            int r = sprite.row();
            if (r >= 0 && r < rows) {
                if (spritesByRow[r] == null) spritesByRow[r] = new ArrayList<>(4);
                spritesByRow[r].add(sprite);
            }
            if (sprite.preset() != null) {
                if (animatedSprites == null) animatedSprites = new ArrayList<>(4);
                animatedSprites.add(sprite);
            }
            if (transition != null && sprite.preset() == null) {
                CanvasTransition.State moving = motion(sprite.group(), null, last);
                if (moving != null
                        && !moving.settled()
                        && (moving.visible() || sprite.action() != null)) {
                    if (movingSprites == null) movingSprites = new ArrayList<>(8);
                    movingSprites.add(sprite);
                }
            }
        }
        List<Label>[] labelsByRow = new List[rows];
        for (int i = 0, n = labels.size(); i < n; i++) {
            Label label = labels.get(i);
            int r = label.row();
            if (r >= 0 && r < rows) {
                if (labelsByRow[r] == null) labelsByRow[r] = new ArrayList<>(4);
                labelsByRow[r].add(label);
            }
        }

        int[] cutsBuf = new int[16];
        Component negLineWidth = space(-lineWidth);
        Component posLineWidth = space(lineWidth);

        for (int row = 0; row < rows; row++) {
            // Hit advances come first so getStyleAtWidth sees a positive, monotonic click grid.
            // Following negative advances paint the visual layers on the same coordinates.
            List<Hit> rowHits = hitsByRow[row];
            if (rowHits == null) {
                result.append(posLineWidth);
            } else {
                int needed = 2 + rowHits.size() * 2;
                if (cutsBuf.length < needed) {
                    cutsBuf = new int[Math.max(needed, cutsBuf.length * 2)];
                }
                int count = 0;
                cutsBuf[count++] = 0;
                cutsBuf[count++] = lineWidth;
                for (int i = 0, n = rowHits.size(); i < n; i++) {
                    Hit hit = rowHits.get(i);
                    cutsBuf[count++] = hit.x();
                    cutsBuf[count++] = hit.x() + hit.width();
                }
                Arrays.sort(cutsBuf, 0, count);
                int unique = 1;
                for (int i = 1; i < count; i++) {
                    if (cutsBuf[i] != cutsBuf[unique - 1]) {
                        cutsBuf[unique++] = cutsBuf[i];
                    }
                }
                for (int i = 0; i + 1 < unique; i++) {
                    int start = cutsBuf[i];
                    int end = cutsBuf[i + 1];
                    Hit found = null;
                    for (int h = 0, hn = rowHits.size(); h < hn; h++) {
                        Hit hit = rowHits.get(h);
                        if (start >= hit.x() && end <= hit.x() + hit.width()) {
                            found = hit;
                        }
                    }
                    Component region = space(end - start);
                    if (found != null) {
                        region = interactive(region, found.action(), found.tooltip());
                    }
                    result.append(region);
                }
            }
            result.append(negLineWidth);
            List<Sprite> rowSprites = spritesByRow[row];
            if (rowSprites != null) {
                for (int s = 0, sn = rowSprites.size(); s < sn; s++) {
                    Sprite sprite = rowSprites.get(s);
                    CanvasTransition.State moving = motion(sprite.group(), sprite.preset(), last);
                    if (moving != null && !moving.visible()) continue;
                    boolean shifted = moving != null && !moving.settled();
                    result.append(space(sprite.x()));
                    if (sprite.preset() != null)
                        result.append(Component.text("\uE000").font(sprite.skin().font()));
                    if (shifted) result.append(TRANSITION_ENTER);
                    List<Slice> skinSlices = slices(sprite.skin());
                    for (int k = 0, kn = skinSlices.size(); k < kn; k++) {
                        Slice slice = skinSlices.get(k);
                        Component glyph =
                                Component.text(String.valueOf((char) slice.glyph()))
                                        .font(sprite.skin().font())
                                        .color(NamedTextColor.WHITE);
                        if (sprite.preset() != null)
                            glyph =
                                    glyph.color(
                                            TextColor.color(
                                                    sprite.preset().color(sprite.progress())));
                        if (shifted) glyph = glyph.color(TextColor.color(moving.color()));
                        if (sprite.action() != null || sprite.tooltip() != null) {
                            glyph = interactive(glyph, sprite.action(), sprite.tooltip());
                        }
                        result.append(glyph);
                        // Bitmap advances trim transparent right edges. Restore the
                        // texture cell width using the compiled, measured advance.
                        result.append(space(slice.width() - slice.advance()));
                    }
                    if (sprite.preset() != null) {
                        result.append(Component.text("\uE001").font(sprite.skin().font()));
                    }
                    if (shifted) result.append(TRANSITION_EXIT);
                    result.append(space(-sprite.x() - sprite.skin().width()));
                }
            }
            // Space-only rows lack the CPU draw bounds required by modern client hit testing.
            // Six overlapping existing 36px bounds glyphs cover the fixed 80x54 click cell.
            // They also keep the shader-shifted run inside the client's CPU clipping bounds.
            if (animatedSprites != null) {
                for (int s = 0, sn = animatedSprites.size(); s < sn; s++) {
                    Sprite sprite = animatedSprites.get(s);
                    int offset = row - sprite.row();
                    if (offset != 0 && (offset != 2 || sprite.action() == null)) continue;
                    int cells = sprite.action() == null ? 1 : 3;
                    for (int cell = 0; cell < cells; cell++) {
                        int at = sprite.x() + (cells == 1 ? 0 : (cell - 1) * 22);
                        Component bounds = ANIM_BOUNDS_GLYPH;
                        if (sprite.action() != null || sprite.tooltip() != null) {
                            bounds = interactive(bounds, sprite.action(), sprite.tooltip());
                        }
                        result.append(space(at));
                        result.append(bounds);
                        result.append(space(-at - 37));
                    }
                }
            }
            if (movingSprites != null) {
                for (int s = 0, sn = movingSprites.size(); s < sn; s++) {
                    transitionBounds(result, movingSprites.get(s), row);
                }
            }
            List<Label> rowLabels = labelsByRow[row];
            if (rowLabels != null) {
                for (int l = 0, ln = rowLabels.size(); l < ln; l++) {
                    Label label = rowLabels.get(l);
                    // Vanilla text colour carries no opacity: a label waits until its group
                    // settles.
                    if (transition != null
                            && !transition.state(label.group(), direction, tick, last).settled()) {
                        continue;
                    }
                    result.append(space(label.x()));
                    MeasuredText measured = label.text();
                    if (label.action() != null) {
                        // Apply actions before native CJK positioning adds its off-screen advances.
                        List<MeasuredGlyph> original = measured.glyphs();
                        List<MeasuredGlyph> bound = new ArrayList<>(original.size());
                        for (int g = 0, gn = original.size(); g < gn; g++) {
                            MeasuredGlyph glyph = original.get(g);
                            bound.add(
                                    new MeasuredGlyph(
                                            interactive(glyph.component(), label.action()),
                                            glyph.advance()));
                        }
                        measured = new MeasuredText(bound);
                    }
                    Component text =
                            measured.component().colorIfAbsent(TextColor.color(label.color()));
                    result.append(text);
                    result.append(space(-label.x() - label.text().advance()));
                }
            }
            result.append(posLineWidth);
            if (row < rows - 1) {
                result.append(Component.newline());
            }
        }
        return result.build().shadowColor(ShadowColor.none());
    }

    /**
     * A moving sprite is drawn far off-screen on the CPU and moved back by the shader. Invisible
     * bounds glyphs at its final position keep the row inside the client's draw bounds; for a
     * clickable sprite they cover its whole cell so hit testing keeps working while it moves. A
     * glyph line holds up to four rows, so taller sprites get another strip every fourth row.
     */
    private void transitionBounds(TextComponent.Builder result, Sprite sprite, int row) {
        int offset = row - sprite.row();
        int height = sprite.skin().rows();
        if (offset < 0 || offset >= height || offset % 4 != 0) return;
        if (sprite.action() == null && sprite.tooltip() == null && offset != 0) return;
        int strip = Math.min(4, height - offset) * 9;
        int span =
                sprite.action() == null && sprite.tooltip() == null
                        ? 9
                        : Math.min(strip, Math.max(9, sprite.skin().width()));
        Bounds bounds = BOUNDS.getFirst();
        for (int i = 0, n = BOUNDS.size(); i < n; i++) {
            Bounds candidate = BOUNDS.get(i);
            if (candidate.size() <= span) bounds = candidate;
        }
        int width =
                sprite.action() == null && sprite.tooltip() == null
                        ? bounds.size()
                        : sprite.skin().width();
        int count = Math.max(1, (width + bounds.size() - 1) / bounds.size());
        for (int cell = 0; cell < count; cell++) {
            int at =
                    sprite.x() + Math.min(cell * bounds.size(), Math.max(0, width - bounds.size()));
            Component glyph = bounds.component();
            if (sprite.action() != null || sprite.tooltip() != null) {
                glyph = interactive(glyph, sprite.action(), sprite.tooltip());
            }
            result.append(space(at));
            result.append(glyph);
            result.append(space(-at - bounds.advance()));
        }
    }

    /** The glyphs a sprite paints left to right: its slices, else its equal texture columns. */
    private static List<Slice> slices(Skin skin) {
        if (!skin.slices().isEmpty()) {
            return skin.slices();
        }
        List<Slice> columns = new ArrayList<>();
        for (int column = 0; column < skin.columns(); column++) {
            Integer measured = Kt.getOrNull(skin.advances(), column);
            columns.add(
                    new Slice(
                            skin.glyph() + column,
                            skin.width() / skin.columns(),
                            measured != null ? measured : glyphWidth(skin.glyph() + column)));
        }
        return columns;
    }

    public void densitySlider(int x, int row, String selected, MenuLanguage language) {
        List<String> ids = Kt.listOf("off", "low", "medium", "high");
        List<String> actions = new ArrayList<>();
        for (String id : ids) {
            actions.add("density_" + id);
        }
        slider(
                x,
                row,
                ids.indexOf(Kt.lower(selected)),
                MenuDialog.densityLabel(selected, language),
                actions);
    }

    public void slider(int x, int row, int selected, String valueLabel, List<String> actions) {
        slider(x, row, selected, valueLabel, actions, 8, false);
    }

    public void slider(
            int x,
            int row,
            int selected,
            String valueLabel,
            List<String> actions,
            int textSize,
            boolean bold) {
        Kt.require(actions.size() >= 2 && actions.size() <= 8);
        MeasuredText label = prepare(valueLabel, textSize, bold, true).fit(52);
        text(
                x - 8 - label.width(),
                row + (textSize == 8 ? 1 : 0),
                label,
                null,
                null,
                true,
                textSize,
                bold);
        String previous =
                selected >= 1 && selected < actions.size() ? actions.get(selected - 1) : null;
        String next =
                selected >= 0 && selected < actions.size() - 1 ? actions.get(selected + 1) : null;
        sprite(x, row, new Skin(previous == null ? 0xE222 : 0xE220, 18, 2), previous);
        sprite(x + 146, row, new Skin(next == null ? 0xE223 : 0xE221, 18, 2), next);
        for (int index = 0; index < actions.size(); index++) {
            int start = 120 * index / actions.size();
            int end = 120 * (index + 1) / actions.size();
            sprite(
                    x + 22 + start,
                    row,
                    new Skin(sliderGlyph(actions.size(), selected, index), end - start, 2),
                    actions.get(index));
        }
    }

    public static int sliderGlyph(int count, int selected, int column) {
        return DialogCanvasMetrics.sliderGlyph(count, selected, column);
    }

    public static int glyphWidth(int glyph) {
        return DialogCanvasMetrics.glyphWidth(glyph);
    }

    public static Component space(float width) {
        return DialogCanvasMetrics.space(width);
    }

    public static Component space(int width) {
        return DialogCanvasMetrics.space(width);
    }

    // ASCII metrics come from the bundled menu font, independent of GUI
    // scale, Force Unicode Font, or another pack's minecraft:default.
    public static int textWidth(String text) {
        return textWidth(text, 8, false, LABEL_FONT);
    }

    public static int textWidth(String text, int textSize) {
        return textWidth(text, textSize, false, LABEL_FONT);
    }

    public static int textWidth(String text, int textSize, boolean bold) {
        return textWidth(text, textSize, bold, LABEL_FONT);
    }

    public static int textWidth(String text, int textSize, boolean bold, Key font) {
        return DialogCanvasMetrics.textWidth(text, textSize, bold, font);
    }

    public static String fit(String text, int pixels) {
        return fit(text, pixels, 8, false, LABEL_FONT);
    }

    public static String fit(String text, int pixels, int textSize) {
        return fit(text, pixels, textSize, false, LABEL_FONT);
    }

    public static String fit(String text, int pixels, int textSize, boolean bold) {
        return fit(text, pixels, textSize, bold, LABEL_FONT);
    }

    public static String fit(String text, int pixels, int textSize, boolean bold, Key font) {
        return DialogCanvasMetrics.fit(text, pixels, textSize, bold, font);
    }
}
