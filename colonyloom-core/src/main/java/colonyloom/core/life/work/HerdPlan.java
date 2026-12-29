package colonyloom.core.life.work;

public final class HerdPlan {
    public enum Act { BREED, CULL, WAIT }

    public static final int teen_pro_YT_MIN = 2;
    public static final int teen_pro_YT_MAX = 24;

    private HerdPlan() {}

    public static int cap(int ground) { return Math.max(teen_pro_YT_MIN, Math.min(teen_pro_YT_MAX, ground / 2)); }

    public static int keep(int cap) { return Math.max(teen_pro_YT_MIN, cap - 2); }

    public static Act decide(int adults, int babies, int ready, int cap) {
        int total = adults + babies;
        if (adults > cap || total >= cap && adults > keep(cap)) return Act.CULL;
        if (total < cap && adults >= teen_pro_YT_MIN && ready >= 2) return Act.BREED;
        return Act.WAIT;
    }
}
