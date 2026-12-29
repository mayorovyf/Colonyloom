package colonyloom.minecraft.life.block;

import colonyloom.core.life.structure.BuildDesigns;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.core.life.content.LifeIds;

public enum ColonyBlockKind {
    TOWN_HALL("town_hall", null),
    BUILDER_HUT("builder_hut", LifeIds.teen_pro_YT_BUILDER),
    CARPENTER_HUT("carpenter_hut", "colonyloom:carpenter"),
    COURIER_HUT("courier_hut", "colonyloom:courier"),
    INFIRMARY("infirmary", LifeIds.teen_pro_YT_DOCTOR),
    RESIDENCE("residence", null),
    TAVERN("tavern", null),
    WAREHOUSE("warehouse", null),
    FARMER("farmer", "teen_pro_yt:farmer"),
    FISHERMAN("fisherman", "teen_pro_yt:fisher"),
    LUMBERJACK("lumberjack", "teen_pro_yt:lumberjack"),
    MINER("miner", "teen_pro_yt:miner"),
    QUARRY("quarry", "teen_pro_yt:quarrier"),
    SMELTERY("smeltery", "teen_pro_yt:smelter"),
    STONE_SMELTERY("stone_smeltery", "teen_pro_yt:stone_smelter"),
    BAKER("baker", "teen_pro_yt:baker"),
    COOK("cook", "teen_pro_yt:cook"),
    KITCHEN("kitchen", "teen_pro_yt:chef"),
    STONEMASON("stonemason", "teen_pro_yt:stonemason"),
    CRUSHER("crusher", "teen_pro_yt:crusher"),
    SIFTER("sifter", "teen_pro_yt:sifter"),
    GLASSBLOWER("glassblower", "teen_pro_yt:glassblower"),
    DYER("dyer", "teen_pro_yt:dyer"),
    FLETCHER("fletcher", "teen_pro_yt:fletcher"),
    BLACKSMITH("blacksmith", "teen_pro_yt:blacksmith"),
    MECHANIC("mechanic", "teen_pro_yt:mechanic"),
    CONCRETE_MIXER("concrete_mixer", "teen_pro_yt:concrete_mixer"),
    ALCHEMIST("alchemist", "teen_pro_yt:alchemist"),
    ENCHANTER("enchanter", "teen_pro_yt:enchanter"),
    PLANTATION("plantation", "teen_pro_yt:planter"),
    FLORIST("florist", "teen_pro_yt:florist"),
    COMPOSTER("composter", "teen_pro_yt:composter"),
    BEEKEEPER("beekeeper", "teen_pro_yt:beekeeper"),
    SHEPHERD("shepherd", "teen_pro_yt:shepherd"),
    COWBOY("cowboy", "teen_pro_yt:cowhand"),
    SWINEHERD("swineherd", "teen_pro_yt:swineherd"),
    CHICKEN_HERDER("chicken_herder", "teen_pro_yt:chicken_herder"),
    RABBIT_HUTCH("rabbit_hutch", "teen_pro_yt:rabbit_herder"),
    STABLE("stable", "teen_pro_yt:stablehand"),
    GUARD_TOWER("guard_tower", "teen_pro_yt:guard"),
    BARRACKS("barracks", "teen_pro_yt:soldier"),
    BARRACKS_TOWER("barracks_tower", "teen_pro_yt:soldier"),
    GATEHOUSE("gatehouse", "teen_pro_yt:gatekeeper"),
    ARCHERY("archery", "teen_pro_yt:archer"),
    COMBAT_ACADEMY("combat_academy", "teen_pro_yt:knight"),
    LIBRARY("library", "teen_pro_yt:scholar"),
    SCHOOL("school", "teen_pro_yt:teacher"),
    LABORATORY("laboratory", "teen_pro_yt:alchemist"),
    INSTITUTE("institute", "teen_pro_yt:scholar"),
    UNIVERSITY("university", "teen_pro_yt:researcher"),
    GRAVEYARD("graveyard", "teen_pro_yt:undertaker"),
    MYSTICAL_SITE("mystical_site", null),
    NETHER_WORKER("nether_worker", "teen_pro_yt:nether_worker");

    private final String teen_pro_YT_id;
    private final String teen_pro_YT_profession;

    ColonyBlockKind(String id, String profession) {
        teen_pro_YT_id = id;
        teen_pro_YT_profession = profession;
    }

    public String id() { return teen_pro_YT_id; }

    public String profession() { return teen_pro_YT_profession; }

    public BuildPlan plan() { return BuildDesigns.plan(teen_pro_YT_id); }

    public boolean storage() { return this == WAREHOUSE || this == COURIER_HUT; }

    public static ColonyBlockKind byId(String id) {
        for (ColonyBlockKind kind : values()) if (kind.teen_pro_YT_id.equals(id)) return kind;
        return null;
    }
}
