package colonyloom.minecraft.life;

import colonyloom.core.colony.ColonyRuntime;
import java.util.Map;
import java.util.UUID;

final class WarRules {
    static final int HOLD = 30;
    static final int RANGE = 320;
    static final long TRUCE = 24000;
    static final long TIMEOUT = 12000;

    static int progress(int previous, boolean attackers, boolean contested) {
        return attackers && !contested ? Math.min(HOLD, previous + 1) : 0;
    }

    static boolean canFight(ColonyRuntime a, ColonyRuntime b, double squared, long now, long peaceA, long peaceB) {
        return a.available() && b.available() && !a.colonyId().equals(b.colonyId())
                && !a.ownerId().equals(b.ownerId()) && a.territory().dimension().equals(b.territory().dimension())
                && squared <= RANGE * RANGE && now >= peaceA && now >= peaceB;
    }

    static boolean independent(ColonyRuntime c) {
        return c.ownerId().equals(c.colonyId()) || Frontier.INDEPENDENT.equals(c.ownerId());
    }
    static UUID conquestOwner(ColonyRuntime winner,boolean npc) {
        return !npc || independent(winner) ? winner.colonyId() : winner.ownerId();
    }

    static ColonyRuntime captured(ColonyRuntime defeated, UUID newOwner) {
        if (!defeated.available() || newOwner.equals(defeated.ownerId())) throw new IllegalStateException("Invalid capture");
        return new ColonyRuntime(defeated.colonyId(), defeated.name(), defeated.territory(), newOwner,
                Map.of(), Math.incrementExact(defeated.revision()), Math.incrementExact(defeated.authorityRevision()), false, null, false);
    }
}
