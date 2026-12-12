package online.toraka.dialogmenu;

/** Item icon display specification with material reference, count, and fallback. */
public record ItemDisplay(ItemReference material, ItemReference fallback, int amount, String path) {

    /** {@code copy(fallback = fallback)}. */
    public ItemDisplay withFallback(ItemReference replacement) {
        return new ItemDisplay(material, replacement, amount, path);
    }
}
