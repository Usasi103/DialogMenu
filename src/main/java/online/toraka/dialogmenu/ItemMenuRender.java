package online.toraka.dialogmenu;

import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import java.util.List;
import java.util.Map;

/** Renders item-backed menu entries onto a dialog canvas. */
public record ItemMenuRender(
        List<DialogBody> bodies, List<ActionButton> buttons, Map<String, ItemDisplay> guards) {}
