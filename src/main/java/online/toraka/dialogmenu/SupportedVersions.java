package online.toraka.dialogmenu;

/** Minecraft / Paper runtime version checks shared by fullscreen and resource-pack overlays. */
public final class SupportedVersions {

    private SupportedVersions() {}

    /** Public DialogMenu supports fullscreen on Paper 26.3 and 26.4 (including 26.4.x point releases). */
    public static boolean supportsFullscreen(String version) {
        if (version == null) {
            return false;
        }
        return version.equals("26.3")
                || version.startsWith("26.3.")
                || version.equals("26.4")
                || version.startsWith("26.4.");
    }

    /** True when the running server uses Minecraft 26.4+ shader layout (overlay_26_4). */
    public static boolean is26_4(String version) {
        return version != null && (version.equals("26.4") || version.startsWith("26.4."));
    }
}
