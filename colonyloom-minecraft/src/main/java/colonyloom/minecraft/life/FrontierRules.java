package colonyloom.minecraft.life;

final class FrontierRules {
    private FrontierRules() {}

    static int capacity(int tier, int discoveries) {
        return 3 + tier + (discoveries > 0 ? 1 : 0);
    }

    static int upgradeCost(int tier, int discoveries) {
        if (tier < 1 || tier >= 5 || tier >= 3 && discoveries < 3) return -1;
        return 4 * tier;
    }

    static boolean canInvite(int residents, int beds, long tick, long next, int bread) {
        return residents < beds && tick >= next && bread >= 8;
    }
}
