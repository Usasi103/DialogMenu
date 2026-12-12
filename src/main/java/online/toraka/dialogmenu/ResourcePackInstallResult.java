package online.toraka.dialogmenu;

import java.nio.file.Path;
import java.util.List;

/** Outcome summary produced after exporting or installing a menu resource pack. */
public record ResourcePackInstallResult(
        Path exportedZip,
        AvailableResourceProvider provider,
        int changed,
        List<String> conflicts) {}
