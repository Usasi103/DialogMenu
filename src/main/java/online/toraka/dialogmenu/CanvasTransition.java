package online.toraka.dialogmenu;

import java.util.Map;

/**
 * Fade-and-slide timing for canvas element groups, in server ticks and GUI pixels. Group {@code
 * n} enters {@code n * stagger} ticks after group 0 and slides in from {@code -distance}; on exit
 * the groups leave in reverse order and keep sliding to {@code +distance}. Vanilla text colour has
 * no opacity, so text is drawn only while its group is settled.
 */
public record CanvasTransition(int stagger, int enter, int exit, int distance) {

    public static final int MAX_GROUP = 15;
    public static final int MAX_STAGGER = 20;
    public static final int MAX_DURATION = 40;
    public static final int MAX_DISTANCE = 32;

    public CanvasTransition {
        Kt.require(stagger >= 0 && stagger <= MAX_STAGGER, () -> "stagger 需要 0–20 tick");
        Kt.require(enter >= 1 && enter <= MAX_DURATION, () -> "enter 需要 1–40 tick");
        Kt.require(exit >= 1 && exit <= MAX_DURATION, () -> "exit 需要 1–40 tick");
        Kt.require(distance >= 0 && distance <= MAX_DISTANCE, () -> "distance 需要 0–32 像素");
    }

    public enum Direction {
        ENTER,
        EXIT
    }

    /** One group at one tick: horizontal offset, opacity 0–255, and whether it draws normally. */
    public record State(int offset, int alpha, boolean settled) {

        public boolean visible() {
            return alpha > 0;
        }

        /** Vertex colour read by the GUI shader on position band 300: R offset+128, G alpha. */
        int color() {
            return (offset + 128) << 16 | alpha << 8 | 216;
        }
    }

    public State state(int group, Direction direction, int tick, int lastGroup) {
        if (direction == Direction.EXIT) {
            double q = clamp((tick - (lastGroup - group) * (double) stagger) / exit);
            return new State(
                    (int) Math.round(q * distance), (int) Math.round((1 - q) * 255), q <= 0);
        }
        double p = clamp((tick - group * (double) stagger) / enter);
        return new State((int) Math.round((p - 1) * distance), (int) Math.round(p * 255), p >= 1);
    }

    /** Tick at which an entry has settled or an exit has finished. */
    public int duration(Direction direction, int lastGroup) {
        return lastGroup * stagger + (direction == Direction.EXIT ? exit : enter);
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    /**
     * A page's {@code Transition} block. Unset timing fields inherit {@code animations.yml}; {@code
     * groups} maps element IDs to their group, other elements belong to group 0.
     */
    public record Config(
            Integer stagger,
            Integer enter,
            Integer exit,
            Integer distance,
            Map<String, Integer> groups) {

        public Config {
            groups = Map.copyOf(groups);
        }

        public CanvasTransition resolve(CanvasTransition defaults) {
            return new CanvasTransition(
                    stagger != null ? stagger : defaults.stagger(),
                    enter != null ? enter : defaults.enter(),
                    exit != null ? exit : defaults.exit(),
                    distance != null ? distance : defaults.distance());
        }
    }
}
