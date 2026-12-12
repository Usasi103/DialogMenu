package online.toraka.dialogmenu;

import net.kyori.adventure.text.Component;

/** Resolved menu image descriptor with glyph metrics and source metadata. */
public record MenuImage(Component component, int advance) {}
