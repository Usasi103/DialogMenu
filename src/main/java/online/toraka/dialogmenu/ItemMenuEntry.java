package online.toraka.dialogmenu;

import java.util.List;

/** Menu entry pairing an item display with its interactive action binding. */
public record ItemMenuEntry(
        String kind, String name, List<String> description, ItemDisplay display, String action) {}
