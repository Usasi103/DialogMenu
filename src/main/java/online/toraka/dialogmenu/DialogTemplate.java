package online.toraka.dialogmenu;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A parsed canvas page. {@code transition} is the page's fade-and-slide block with element
 * groups, or null when the page has no transition. {@code footer} is an optional native bottom
 * close button label (useful for scrollable tall canvases).
 */
public record DialogTemplate(
        String id,
        String title,
        int width,
        int rows,
        boolean hideFocus,
        DialogCanvas.Skin background,
        Map<String, List<String>> variables,
        List<TemplateElement> elements,
        Map<String, String> placeholders,
        CanvasTransition.Config transition,
        String footer) {

    /** No native footer button. */
    public DialogTemplate(
            String id,
            String title,
            int width,
            int rows,
            boolean hideFocus,
            DialogCanvas.Skin background,
            Map<String, List<String>> variables,
            List<TemplateElement> elements,
            Map<String, String> placeholders,
            CanvasTransition.Config transition) {
        this(
                id,
                title,
                width,
                rows,
                hideFocus,
                background,
                variables,
                elements,
                placeholders,
                transition,
                null);
    }

    /** No transition or footer. */
    public DialogTemplate(
            String id,
            String title,
            int width,
            int rows,
            boolean hideFocus,
            DialogCanvas.Skin background,
            Map<String, List<String>> variables,
            List<TemplateElement> elements,
            Map<String, String> placeholders) {
        this(
                id,
                title,
                width,
                rows,
                hideFocus,
                background,
                variables,
                elements,
                placeholders,
                null,
                null);
    }

    /** Kotlin default: no PlaceholderAPI values. */
    public DialogTemplate(
            String id,
            String title,
            int width,
            int rows,
            boolean hideFocus,
            DialogCanvas.Skin background,
            Map<String, List<String>> variables,
            List<TemplateElement> elements) {
        this(
                id,
                title,
                width,
                rows,
                hideFocus,
                background,
                variables,
                elements,
                Collections.emptyMap());
    }

    /** The transition group of an element; elements without {@code Group} belong to group 0. */
    public int group(String element) {
        return transition == null ? 0 : transition.groups().getOrDefault(element, 0);
    }

    /** Each variable keeps a still-valid previous value, else its first (default) option. */
    public Map<String, String> values(Map<String, String> previous) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : variables.entrySet()) {
            String value = previous.get(entry.getKey());
            List<String> options = entry.getValue();
            result.put(
                    entry.getKey(),
                    value != null && options.contains(value) ? value : Kt.first(options));
        }
        return result;
    }
}
