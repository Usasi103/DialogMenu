package online.toraka.dialogmenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

/** Immutable, fully validated movement; offsets use world axes from the opening eye position. */
public record CameraSettings(
        String mode,
        boolean relative,
        double duration,
        boolean loop,
        Point centre,
        double radius,
        double height,
        double startAngle,
        List<Pose> points) {
    public static final CameraSettings NONE =
            new CameraSettings("none", true, 20, true, new Point(0, 0, 0), 6, 3, 0, List.of());

    public record Point(double x, double y, double z) {
        Point plus(Point other) {
            return new Point(x + other.x, y + other.y, z + other.z);
        }

        double distanceSquared(Point other) {
            return Math.pow(x - other.x, 2) + Math.pow(y - other.y, 2) + Math.pow(z - other.z, 2);
        }
    }

    public record Pose(Point position, float yaw, float pitch) {}

    public CameraSettings {
        points = List.copyOf(points);
    }

    public static CameraSettings parse(ConfigurationSection root, String path) {
        if (!root.contains("Camera")) return NONE;
        String at = path + ".Camera";
        if (!root.isConfigurationSection("Camera")) throw bad(at, "需要配置段");
        ConfigurationSection c = root.getConfigurationSection("Camera");
        Object rawMode = c.get("Mode");
        if (!(rawMode instanceof String mode) || !Set.of("none", "orbit", "path").contains(mode))
            throw bad(at + ".Mode", "使用 none / orbit / path");
        Set<String> allowed =
                switch (mode) {
                    case "none" -> Set.of("Mode");
                    case "orbit" ->
                            Set.of(
                                    "Mode",
                                    "Relative",
                                    "Duration",
                                    "Loop",
                                    "Center",
                                    "Radius",
                                    "Height",
                                    "StartAngle");
                    default -> Set.of("Mode", "Relative", "Duration", "Loop", "Points");
                };
        if (!allowed.containsAll(c.getKeys(false)))
            throw bad(at, "未知字段 " + Kt.minus(c.getKeys(false), allowed));
        if (mode.equals("none")) return NONE;
        boolean relative = flag(c, "Relative", true, at);
        boolean loop = flag(c, "Loop", true, at);
        double duration = number(c.get("Duration", 20), 1, 3600, at + ".Duration");
        Point centre = new Point(0, 0, 0);
        double radius = 6, height = 3, angle = 0;
        List<Pose> points = new ArrayList<>();
        if (mode.equals("orbit")) {
            centre = point(c.get("Center", List.of(0, 0, 0)), at + ".Center");
            radius = number(c.get("Radius", 6), 0.5, 48, at + ".Radius");
            height = number(c.get("Height", 3), -48, 48, at + ".Height");
            angle = number(c.get("StartAngle", 0), -360, 360, at + ".StartAngle");
        } else {
            if (!(c.get("Points") instanceof List<?> list) || list.size() < 2 || list.size() > 32)
                throw bad(at + ".Points", "需要 2–32 个 [X, Y, Z, Yaw, Pitch] 路点");
            int index = 0;
            for (Object raw : list) {
                String where = at + ".Points[" + index++ + "]";
                if (!(raw instanceof List<?> p) || p.size() != 5)
                    throw bad(where, "需要 [X, Y, Z, Yaw, Pitch]");
                points.add(
                        new Pose(
                                point(p.subList(0, 3), where),
                                (float) number(p.get(3), -360, 360, where + ".Yaw"),
                                (float) number(p.get(4), -90, 90, where + ".Pitch")));
            }
        }
        return new CameraSettings(
                mode, relative, duration, loop, centre, radius, height, angle, points);
    }

    /** Deterministic position and shortest-arc rotation, independent of server or wall clock. */
    public Pose at(Point anchor, double seconds) {
        Point offset = relative ? anchor : new Point(0, 0, 0);
        double progress = Math.max(0, seconds) / duration;
        progress = loop ? progress % 1.0 : Math.min(1, progress);
        if (mode.equals("orbit")) {
            double radians = Math.toRadians(startAngle + 360 * progress);
            Point focus = centre.plus(offset);
            Point position =
                    focus.plus(
                            new Point(
                                    Math.cos(radians) * radius,
                                    height,
                                    Math.sin(radians) * radius));
            return new Pose(
                    position,
                    (float) Math.toDegrees(Math.atan2(position.x - focus.x, focus.z - position.z)),
                    (float) Math.toDegrees(Math.atan2(height, radius)));
        }
        if (!mode.equals("path")) throw new IllegalStateException("没有自动镜头");
        double segment = progress * (loop ? points.size() : points.size() - 1);
        int index = Math.min((int) segment, points.size() - 1);
        Pose a = points.get(index), b = points.get((index + 1) % points.size());
        double t = segment - index;
        Point p = a.position, q = b.position;
        float yaw = (float) (a.yaw + wrap(b.yaw - a.yaw) * t);
        return new Pose(
                new Point(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t, p.z + (q.z - p.z) * t)
                        .plus(offset),
                yaw,
                (float) (a.pitch + (b.pitch - a.pitch) * t));
    }

    /** Radius/route must stay in a small already-loaded area around the real player. */
    public boolean within(Point anchor, double maximum) {
        Point offset = relative ? anchor : new Point(0, 0, 0);
        if (mode.equals("orbit")) {
            Point focus = centre.plus(offset);
            double horizontal = Math.hypot(focus.x - anchor.x, focus.z - anchor.z) + radius;
            return horizontal * horizontal + Math.pow(focus.y + height - anchor.y, 2)
                    <= maximum * maximum;
        }
        return points.stream()
                .allMatch(
                        p -> p.position.plus(offset).distanceSquared(anchor) <= maximum * maximum);
    }

    private static double wrap(double value) {
        return ((value + 180) % 360 + 360) % 360 - 180;
    }

    private static boolean flag(ConfigurationSection c, String key, boolean fallback, String at) {
        if (c.contains(key) && !c.isBoolean(key)) throw bad(at + "." + key, "需要 true / false");
        return c.getBoolean(key, fallback);
    }

    private static Point point(Object raw, String at) {
        if (!(raw instanceof List<?> p) || p.size() != 3) throw bad(at, "需要三个有限数字 [X, Y, Z]");
        return new Point(
                number(p.get(0), -30_000_000, 30_000_000, at),
                number(p.get(1), -20_000, 20_000, at),
                number(p.get(2), -30_000_000, 30_000_000, at));
    }

    private static double number(Object value, double min, double max, String at) {
        if (!(value instanceof Number n)
                || !Double.isFinite(n.doubleValue())
                || n.doubleValue() < min
                || n.doubleValue() > max) throw bad(at, "需要 " + min + "–" + max + " 范围内有限数字");
        return n.doubleValue();
    }

    private static IllegalArgumentException bad(String at, String message) {
        return new IllegalArgumentException(at + ": " + message);
    }
}
