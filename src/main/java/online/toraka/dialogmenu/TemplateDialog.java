package online.toraka.dialogmenu;

import dev.keystone.task.Task;
import dev.keystone.task.Tasks;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.PaperDialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import io.papermc.paper.registry.set.RegistrySet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;

/** Opens and refreshes template-driven custom dialog canvases for players. */
public final class TemplateDialog {

    private static final String NAMESPACE = "dialogmenu_dialogue";

    /** Not an element ID (those start with a letter): the 1px exit button that ESC triggers. */
    private static final String ESCAPE = "_escape";

    /** Optional native footer close button route (plays exit transition if configured). */
    private static final String FOOTER_CLOSE = "_close";

    /**
     * One shown canvas page. {@code token} prefixes click routes and changes once a click is
     * accepted or the page starts leaving; {@code id} stays fixed for the ESC route. {@code
     * transition} is null for a page without fade-and-slide. Playback state is changed on the main
     * thread only; the packet observer merely clears {@code playing}.
     */
    private static final class Session {
        final Player player;
        final String id = token();
        final String template;
        final Map<String, String> values;
        final Set<String> actions = new LinkedHashSet<>();
        final long opened = System.currentTimeMillis();
        final CanvasTransition transition;
        final Component title;
        final Component footer;
        final int width;
        final Map<String, TemplateElement> elementsById;
        volatile String token = id;
        volatile boolean playing;
        boolean leaving;
        DialogCanvas canvas;
        int last;
        CanvasTransition.Direction direction = CanvasTransition.Direction.ENTER;
        int tick;
        Task playback;
        Runnable after;

        Session(
                Player player,
                String template,
                Map<String, String> values,
                CanvasTransition transition,
                Component title,
                Component footer,
                int width,
                Map<String, TemplateElement> elementsById) {
            this.player = player;
            this.template = template;
            this.values = values;
            this.transition = transition;
            this.title = title;
            this.footer = footer;
            this.width = width;
            this.elementsById = elementsById;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    /**
     * Dialogs this class sent that the packet observer has not seen yet. Kept per player, not per
     * session: the last frame of a leaving page can still be queued when the next page starts, and
     * must not count as a foreign screen.
     */
    private static final Map<UUID, Set<Object>> SENT = new ConcurrentHashMap<>();

    /** Without a packet observer nothing is removed; entries this old were delivered long ago. */
    private static final int SENT_LIMIT = 256;

    private static String token() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private TemplateDialog() {}

    public static void open(Player player, String requested) {
        String id = MenuRuntime.resolveTemplate(requested);
        if (!player.hasPermission("playersettings.use")) {
            return;
        }
        if (!MenuRuntime.templates().containsKey(id)) {
            player.sendMessage("DialogMenu：模板不存在 " + id);
            return;
        }
        MenuResources.open(
                player,
                () -> {
                    MenuDialog.forget(player.getUniqueId());
                    player.closeInventory();
                    show(player, id, Collections.emptyMap());
                });
    }

    /** Optional providers may still be loading, so missing images and PAPI only warn. */
    public static List<String> warnings(Collection<DialogTemplate> templates) {
        List<String> result = new ArrayList<>();
        if (!MenuPlaceholders.enabled()
                && templates.stream().anyMatch(template -> !template.placeholders().isEmpty())) {
            result.add("未启用 PlaceholderAPI：Placeholders 条件均不成立，对应文字显示为不可用");
        }
        for (DialogTemplate template : templates) {
            for (TemplateElement element : template.elements()) {
                Set<MenuImageRequest> requests = new LinkedHashSet<>();
                if (element.image() != null) {
                    requests.add(element.image());
                }
                for (SpriteCase choice : element.cases()) {
                    if (choice.image() != null) {
                        requests.add(choice.image());
                    }
                }
                for (MenuImageRequest request : requests) {
                    String at = template.id() + " 元素 " + element.id();
                    MenuImage image = MenuImages.resolve(request);
                    if (image == null) {
                        result.add(
                                at
                                        + "：图片 "
                                        + request.provider()
                                        + ":"
                                        + request.id()
                                        + " 不可用"
                                        + "（来源插件未启用、尚未加载或 ID 不存在），将显示 [image:"
                                        + request.id()
                                        + "]");
                    } else if (image.advance() > element.width() + 1) {
                        result.add(
                                at
                                        + "：图片 "
                                        + request.id()
                                        + " 宽 "
                                        + (image.advance() - 1)
                                        + " 像素，超出占位宽度 "
                                        + element.width());
                    }
                }
            }
        }
        return result;
    }

    public static void forget(UUID uuid) {
        Session session = SESSIONS.get(uuid);
        if (session != null) discard(session);
    }

    /** Inventory and death screens replace the dialog: the next frame must not cover them. */
    static void halt(UUID uuid) {
        Session session = SESSIONS.get(uuid);
        if (session != null && session.playing) discard(session);
    }

    public static void shutdown() {
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            discard(session);
            if (session.player.isOnline()) session.player.closeDialog();
        }
        SESSIONS.clear();
        SENT.clear();
    }

    /**
     * Redraws every page settled. A page that was leaving completes its navigation instead, so a
     * reload never leaves a half-faded frame on screen.
     */
    public static void reloaded() {
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            boolean leaving = session.leaving;
            Runnable after = session.after;
            discard(session);
            Player player = session.player;
            if (!player.isOnline()) continue;
            if (leaving && after != null) {
                run(session, after);
            } else if (MenuRuntime.templates().containsKey(session.template)
                    && player.hasPermission("playersettings.use")) {
                show(player, session.template, session.values, false);
            } else {
                player.closeDialog();
            }
        }
    }

    /** Called by the read-only Netty observer: a foreign screen or clear stops playback. */
    static void sent(UUID uuid, Object packet) {
        if (SESSIONS.isEmpty()) return;
        if (packet instanceof BundlePacket<?> bundle) {
            for (Object part : bundle.subPackets()) sent(uuid, part);
            return;
        }
        boolean foreign = packet instanceof ClientboundClearDialogPacket;
        if (packet instanceof ClientboundShowDialogPacket dialog) {
            Set<Object> mine = SENT.get(uuid);
            foreign = mine == null || !mine.remove(dialog.dialog());
        }
        if (!foreign) return;
        Session session = SESSIONS.get(uuid);
        if (session != null && session.playing) {
            session.playing = false;
            Tasks.run(() -> discard(session));
        }
    }

    /** Menu variables plus this moment's declared PlaceholderAPI values; names never overlap. */
    private static Map<String, String> context(
            Player player, DialogTemplate template, Map<String, String> values) {
        Map<String, String> result = new LinkedHashMap<>(values);
        result.putAll(MenuPlaceholders.values(player, template.placeholders()));
        return result;
    }

    private static Function<String, String> display(
            Player player, DialogTemplate template, Map<String, String> context) {
        // Kotlin `by lazy`: the fallback text is read at most once, only when needed.
        String[] unavailable = new String[1];
        java.util.function.Supplier<String> fallback =
                () -> {
                    if (unavailable[0] == null) {
                        unavailable[0] = MenuPlaceholders.unavailable(player);
                    }
                    return unavailable[0];
                };
        return source ->
                TemplateRenderer.display(
                        source,
                        key -> {
                            if (key.equals("player")) {
                                return player.getName();
                            }
                            if (key.equals("uuid")) {
                                return player.getUniqueId().toString();
                            }
                            if (template.variables().containsKey(key)) {
                                return context.get(key);
                            }
                            if (template.placeholders().containsKey(key)) {
                                String value = context.get(key);
                                return value != null ? value : fallback.get();
                            }
                            if (key.equals("ping")) {
                                return String.valueOf(player.getPing());
                            }
                            if (key.equals("world")) {
                                return player.getWorld().getName();
                            }
                            return null;
                        },
                        token -> {
                            String value = MenuPlaceholders.resolve(player, token);
                            return value != null ? value : fallback.get();
                        });
    }

    private static void show(Player player, String id, Map<String, String> previous) {
        show(player, id, previous, true);
    }

    /**
     * Draws a page. {@code enter} plays its entry transition (arriving from another page or menu);
     * redraws of the same page appear settled at once.
     */
    private static void show(
            Player player, String id, Map<String, String> previous, boolean enter) {
        if (!DialogCamera.prepare(player, id)) return;
        DialogTemplate template = Kt.getValue(MenuRuntime.templates(), id);
        Map<String, String> values = template.values(previous);
        Map<String, String> context = context(player, template, values);
        AnimationSettings settings = MenuRuntime.animationSettings();
        CanvasTransition transition =
                template.transition() != null && settings.transitionEnabled()
                        ? template.transition().resolve(settings.transition())
                        : null;
        Session replaced = SESSIONS.get(player.getUniqueId());
        if (replaced != null) stopPlayback(replaced);
        RichMenuText richText = MenuImages.text(player);
        Map<String, TemplateElement> elementsById =
                new java.util.HashMap<>(template.elements().size() * 2);
        for (TemplateElement candidate : template.elements()) {
            elementsById.put(candidate.id(), candidate);
        }
        Component footerLabel =
                template.footer() != null
                        ? richText.component(
                                display(player, template, context).apply(template.footer()))
                        : null;
        Session session =
                new Session(
                        player,
                        id,
                        values,
                        transition,
                        richText.component(template.title()),
                        footerLabel,
                        template.width() + (template.hideFocus() ? 24 : 10),
                        elementsById);
        session.canvas =
                TemplateRenderer.render(
                        template,
                        context,
                        display(player, template, context),
                        richText,
                        action -> {
                            session.actions.add(action);
                            return DialogClicks.custom(
                                    Key.key(NAMESPACE, session.token + "/" + action));
                        });
        session.last = session.canvas.lastGroup();
        SESSIONS.put(player.getUniqueId(), session);
        if (transition != null && enter) {
            play(session, CanvasTransition.Direction.ENTER);
        } else {
            send(session);
        }
    }

    /** Sends frame 0 and resends the canvas once per server tick until the transition ends. */
    private static void play(Session session, CanvasTransition.Direction direction) {
        session.direction = direction;
        session.tick = 0;
        session.canvas.transition(session.transition, direction, 0);
        send(session);
        session.playing = true;
        session.playback = Tasks.timer(1, 1, task -> step(session, task));
    }

    private static void step(Session session, Task task) {
        Player player = session.player;
        if (!session.playing
                || SESSIONS.get(player.getUniqueId()) != session
                || !player.isOnline()) {
            task.cancel();
            return;
        }
        try {
            session.tick++;
            boolean done =
                    session.tick >= session.transition.duration(session.direction, session.last);
            if (done && session.direction == CanvasTransition.Direction.EXIT) {
                discard(session);
                run(session, session.after);
                return;
            }
            if (done) {
                stopPlayback(session);
                session.canvas.transition(null, null, 0);
            } else {
                session.canvas.transition(session.transition, session.direction, session.tick);
            }
            send(session);
        } catch (RuntimeException error) {
            discard(session);
            MenuLog.warning("画布转场停止：" + error.getMessage());
        }
    }

    private static void send(Session session) {
        Player player = session.player;
        Component content = session.canvas.build();
        ActionButton camera = DialogCamera.escape(player);
        DialogType dialogType;
        if (session.footer != null) {
            ActionButton closeButton =
                    ActionButton.create(
                            session.footer,
                            null,
                            150,
                            DialogAction.customClick(
                                    Key.key(NAMESPACE, session.id + "/" + FOOTER_CLOSE), null));
            dialogType = DialogType.notice(closeButton);
        } else {
            // A transition page needs to hear about ESC, or the next frame would reopen it.
            ActionButton exit =
                    camera != null || session.transition == null
                            ? camera
                            : ActionButton.create(
                                    Component.empty(),
                                    null,
                                    1,
                                    DialogAction.customClick(
                                            Key.key(NAMESPACE, session.id + "/" + ESCAPE), null));
            // An empty dialog list has no native buttons. The canvas supplies its own close button;
            // ESC remains available.
            dialogType =
                    DialogType.dialogList(RegistrySet.keySet(RegistryKey.DIALOG))
                            .exitAction(exit)
                            .build();
        }
        Dialog dialog =
                Dialog.create(
                        factory ->
                                factory.empty()
                                        .base(
                                                DialogBase.builder(Component.empty())
                                                        .externalTitle(session.title)
                                                        .canCloseWithEscape(true)
                                                        .pause(false)
                                                        .afterAction(
                                                                DialogBase.DialogAfterAction.NONE)
                                                        .body(
                                                                Kt.listOf(
                                                                        DialogBody.plainMessage(
                                                                                content,
                                                                                session.width)))
                                                        .build())
                                        .type(dialogType));
        Set<Object> mine =
                SENT.computeIfAbsent(
                        player.getUniqueId(), ignored -> ConcurrentHashMap.newKeySet());
        if (mine.size() >= SENT_LIMIT) mine.clear();
        mine.add(PaperDialog.bukkitToMinecraftHolder(dialog));
        DialogCamera.show(player, dialog);
    }

    /**
     * Plays the shown page's exit, then runs {@code after}. Without a transition, or once the page
     * was closed or replaced, {@code after} runs at once. A second navigation during the same exit
     * replaces the pending one.
     */
    private static void leave(Player player, Runnable after) {
        Session session = SESSIONS.get(player.getUniqueId());
        if (session == null || session.transition == null || !player.isOnline()) {
            after.run();
            return;
        }
        session.after = after;
        if (session.leaving) return;
        stopPlayback(session);
        session.leaving = true;
        session.token = token();
        play(session, CanvasTransition.Direction.EXIT);
    }

    private static void run(Session session, Runnable after) {
        if (after == null || !session.player.isOnline()) return;
        try {
            after.run();
        } catch (RuntimeException error) {
            MenuLog.warning("画布离场后的动作失败：" + error.getMessage());
        }
    }

    private static void stopPlayback(Session session) {
        session.playing = false;
        if (session.playback != null) session.playback.cancel();
        session.playback = null;
    }

    private static void discard(Session session) {
        stopPlayback(session);
        SESSIONS.remove(session.player.getUniqueId(), session);
    }

    static void quit(PlayerQuitEvent event) {
        forget(event.getPlayer().getUniqueId());
        SENT.remove(event.getPlayer().getUniqueId());
    }

    static void clicked(PlayerCustomClickEvent event) {
        if (!event.getIdentifier().namespace().equals(NAMESPACE)) {
            return;
        }
        if (!(event.getCommonConnection() instanceof PlayerGameConnection connection)) {
            return;
        }
        Player player = connection.getPlayer();
        if (player == null) {
            return;
        }
        String route = event.getIdentifier().value();
        Tasks.run(() -> handleClick(player, route));
    }

    private static void handleClick(Player player, String route) {
        if (!player.isOnline()) {
            return;
        }
        Session session = SESSIONS.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        // ESC: the client has already closed the page; only playback and the session remain.
        if (route.equals(session.id + "/" + ESCAPE)) {
            discard(session);
            return;
        }
        if (route.equals(session.id + "/" + FOOTER_CLOSE)) {
            leave(player, player::closeDialog);
            return;
        }
        if (!player.hasPermission("playersettings.use") || session.leaving) {
            return;
        }
        String id = Kt.substringAfter(route, '/');
        if (!route.startsWith(session.token + "/")
                || !session.actions.contains(id)
                || System.currentTimeMillis() - session.opened > 600_000) {
            return;
        }
        DialogTemplate template = MenuRuntime.templates().get(session.template);
        if (template == null) {
            return;
        }
        TemplateElement element = session.elementsById.get(id);
        if (element == null) {
            return;
        }
        // One drawn page accepts one click; a click during the entry stops it where it is.
        stopPlayback(session);
        session.token = token();
        // Placeholder conditions may have changed since the menu was drawn.
        if (!TemplateRenderer.visible(element, context(player, template, session.values))) {
            show(player, template.id(), session.values, false);
            return;
        }
        if (!element.permission().isEmpty() && !player.hasPermission(element.permission())) {
            player.sendMessage("你没有权限执行此操作。");
            show(player, template.id(), session.values, false);
            return;
        }
        ReactionRunner.run(
                element.reaction(),
                new CanvasHost(player, template, new LinkedHashMap<>(session.values)));
    }

    /**
     * A canvas menu's side of a reaction. {@code values} are the page's enum variables; {@code
     * set:} changes them for the rest of the reaction and for the next drawing.
     */
    private static final class CanvasHost implements ReactionRunner.Host {
        private final Player player;
        private final DialogTemplate template;
        private final Map<String, String> values;

        CanvasHost(Player player, DialogTemplate template, Map<String, String> values) {
            this.player = player;
            this.template = template;
            this.values = values;
        }

        @Override
        public Player player() {
            return player;
        }

        @Override
        public String text(String source) {
            return display(player, template, names()).apply(source);
        }

        @Override
        public String commandValue(String name) {
            return switch (name) {
                case "player" -> player.getName();
                case "uuid" -> player.getUniqueId().toString();
                default -> names().get(name);
            };
        }

        @Override
        public Map<String, String> names() {
            return context(player, template, values);
        }

        @Override
        public Component rich(String line) {
            return MenuImages.text(player).component(line);
        }

        @Override
        public void set(String variable, String value) {
            values.put(variable, value);
        }

        @Override
        public void page(String target) {
            navigate(target);
        }

        @Override
        public void open(String target) {
            leave(
                    player,
                    () ->
                            MenuRuntime.open(
                                    player,
                                    Kt.substringBefore(target, '/'),
                                    Kt.substringAfter(target, '/')));
        }

        @Override
        public void close() {
            leave(player, player::closeDialog);
        }

        @Override
        public void refresh() {
            show(player, template.id(), values, false);
        }

        @Override
        public void search() {}

        @Override
        public void template(String target) {
            navigate(target);
        }

        @Override
        public void settle() {
            show(player, template.id(), values, false);
        }

        @Override
        public void failed() {
            player.sendMessage("DialogMenu：指令执行失败，后续动作已停止。");
        }

        /** Another page plays this page's exit and its own entry; the same page only redraws. */
        private void navigate(String target) {
            if (target.equals(template.id())) {
                show(player, target, values, false);
                return;
            }
            Map<String, String> carried = new LinkedHashMap<>(values);
            leave(
                    player,
                    () -> {
                        if (MenuRuntime.templates().containsKey(target)) {
                            show(player, target, carried, true);
                        } else {
                            player.closeDialog();
                        }
                    });
        }
    }
}
