package online.toraka.dialogmenu;

/** Request specifying an image key and layout parameters for menu rendering. */
public record MenuImageRequest(String provider, String id, int row, int column) {

    public MenuImageRequest(String provider, String id) {
        this(provider, id, 0, 0);
    }
}
