package online.toraka.dialogmenu;

import net.kyori.adventure.text.Component;

/** Single rendered text glyph component paired with its pixel advance width. */
public record MeasuredGlyph(Component component, float advance) {}
