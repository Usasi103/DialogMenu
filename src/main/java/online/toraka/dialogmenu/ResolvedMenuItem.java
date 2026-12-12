package online.toraka.dialogmenu;

import org.bukkit.inventory.ItemStack;

/** Result of resolving a menu item display, carrying the item copy or failure reason. */
public record ResolvedMenuItem(ItemStack item, String problem) {

    public boolean available() {
        return problem == null && item != null;
    }
}
