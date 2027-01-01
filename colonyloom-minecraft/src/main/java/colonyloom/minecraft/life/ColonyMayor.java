package colonyloom.minecraft.life;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.colony.Territory;
import colonyloom.core.life.RichText;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.core.life.state.Condition;
import colonyloom.core.life.state.Journal;
import colonyloom.core.life.state.LifeState;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ColonyMayor {
    public record Want(ColonyBlockKind kind, String reason) {}

    private record Rule(ColonyBlockKind kind, int population, int residentsEach) {}

    private record Pick(Container container, int slot) {}

    private record Spot(BlockPos pos, Direction facing) {}

    static final int teen_pro_YT_STEP = 3;
    static final int teen_pro_YT_FIRST_RING = 2;
    static final int teen_pro_YT_LAST_RING = 22;
    static final int teen_pro_YT_CANDIDATES = 48;
    static final int teen_pro_YT_TRIED_KINDS = 4;
    static final int teen_pro_YT_GAP = 2;
    static final int teen_pro_YT_NAMED = 3;
    static final List<int[]> teen_pro_YT_OFFSETS = offsets();
    static final List<Rule> teen_pro_YT_RULES = List.of(
            new Rule(ColonyBlockKind.BUILDER_HUT, 1, 0), new Rule(ColonyBlockKind.RESIDENCE, 1, 4), new Rule(ColonyBlockKind.WAREHOUSE, 1, 0),
            new Rule(ColonyBlockKind.FARMER, 4, 0), new Rule(ColonyBlockKind.GUARD_TOWER, 4, 0), new Rule(ColonyBlockKind.LUMBERJACK, 4, 0), new Rule(ColonyBlockKind.COURIER_HUT, 5, 0), new Rule(ColonyBlockKind.TAVERN, 6, 0),
            new Rule(ColonyBlockKind.INFIRMARY, 6, 0), new Rule(ColonyBlockKind.CARPENTER_HUT, 8, 0),
            new Rule(ColonyBlockKind.SCHOOL, 6, 0), new Rule(ColonyBlockKind.ARCHERY, 7, 0), new Rule(ColonyBlockKind.GATEHOUSE, 9, 0),
            new Rule(ColonyBlockKind.COMBAT_ACADEMY, 11, 0), new Rule(ColonyBlockKind.MINER, 8, 0), new Rule(ColonyBlockKind.COOK, 8, 0), 
            new Rule(ColonyBlockKind.LIBRARY, 10, 0), new Rule(ColonyBlockKind.BAKER, 12, 0), new Rule(ColonyBlockKind.SMELTERY, 12, 0),
            new Rule(ColonyBlockKind.BLACKSMITH, 14, 0), new Rule(ColonyBlockKind.FISHERMAN, 14, 0),
            new Rule(ColonyBlockKind.SHEPHERD, 16, 0), new Rule(ColonyBlockKind.STONEMASON, 16, 0), new Rule(ColonyBlockKind.BARRACKS, 8, 0),
            new Rule(ColonyBlockKind.UNIVERSITY, 8, 0), new Rule(ColonyBlockKind.LABORATORY, 9, 0),
            new Rule(ColonyBlockKind.INSTITUTE, 12, 0));

    private final MinecraftLifeService teen_pro_YT_service;
    private final MinecraftServer teen_pro_YT_server;
    private final Map<UUID, Want> teen_pro_YT_wants = new HashMap<>();
    private final Map<UUID, Integer> teen_pro_YT_cursors = new HashMap<>();

    ColonyMayor(MinecraftLifeService service, MinecraftServer server) {
        teen_pro_YT_service = service;
        teen_pro_YT_server = server;
    }

    private static List<int[]> offsets() {
        List<int[]> offsets = new ArrayList<>();
        for (int ring = teen_pro_YT_FIRST_RING; ring <= teen_pro_YT_LAST_RING; ring++)
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++)
                if (Math.max(Math.abs(dx), Math.abs(dz)) == ring) offsets.add(new int[]{dx * teen_pro_YT_STEP, dz * teen_pro_YT_STEP});
        return List.copyOf(offsets);
    }

    public Want want(UUID colonyId) { return colonyId == null ? null : teen_pro_YT_wants.get(colonyId); }

    void tick(long tick) {
        ColonySites.Settings settings = teen_pro_YT_service.sites().settings();
        if (!settings.mayor() || tick % settings.mayorInterval() != 0) return;
        Set<UUID> planned = new HashSet<>();
        for (ServerLevel level : teen_pro_YT_server.getAllLevels()) {
            for (ColonyBlockEntity hall : ColonyBlocks.loaded(level)) {
                if (hall.colony() == null || hall.mayor() == null || ColonySites.kind(hall.getBlockState()) != ColonyBlockKind.TOWN_HALL) continue;
                if (planned.add(hall.colony())) plan(level, hall);
            }
        }
        teen_pro_YT_wants.keySet().retainAll(planned);
    }

    private void plan(ServerLevel level, ColonyBlockEntity hall) {
        UUID colonyId = hall.colony();
        ColonyRuntime colony = teen_pro_YT_service.colony(colonyId);
        if (colony == null || !colony.available()) return;
        LifeState mayor = teen_pro_YT_service.life().state(hall.mayor());
        if (mayor == null || mayor.deceased() || mayor.child() || !colonyId.equals(mayor.colonyId())) {
            hall.mayor(null);
            teen_pro_YT_wants.remove(colonyId);
            record(colonyId, RichText.key("colonyloom.journal.mayor_gone"), null);
            return;
        }
        List<ColonyBlockEntity> huts = new ArrayList<>();
        for (ColonyBlockEntity hut : ColonyBlocks.loaded(level)) if (colonyId.equals(hut.colony()) && ColonySites.kind(hut.getBlockState()) != null) huts.add(hut);
        huts.sort(Comparator.comparingInt((ColonyBlockEntity hut) -> ColonySites.kind(hut.getBlockState()).ordinal()).thenComparingLong(hut -> hut.getBlockPos().asLong()));
        var director=teen_pro_YT_service.minds();
        boolean hungry=director.famine(colonyId);
        boolean raids=director.threatened(level,colonyId);
        var remote=director.remote(colonyId);
        if (hungry) huts.sort(Comparator.comparingInt(h->ColonySites.kind(h.getBlockState())==ColonyBlockKind.FARMER?0:1));
        if (hire(colonyId, mayor, huts)) return;
        for (ColonyBlockEntity hut : huts) {
            if (hut.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING) continue;
            teen_pro_YT_wants.put(colonyId, new Want(ColonySites.kind(hut.getBlockState()), RichText.key("screen.colonyloom.mayor.building")));
            return;
        }
        for (ColonyBlockEntity hut : huts) {
            ColonyBlockKind kind = ColonySites.kind(hut.getBlockState());
            if (kind != ColonyBlockKind.TOWN_HALL && order(level, colonyId, mayor, hut, kind)) return;
        }
        int population = 0;
        boolean sick = false;
        for (LifeState state : teen_pro_YT_service.life().states()) {
            if (state.deceased() || !colonyId.equals(state.colonyId())) continue;
            population++;
            for (Condition condition : state.conditions()) if (condition.visible()) sick = true;
        }
        Map<ColonyBlockKind, Integer> have = new EnumMap<>(ColonyBlockKind.class);
        for (ColonyBlockEntity hut : huts) have.merge(ColonySites.kind(hut.getBlockState()), 1, Integer::sum);
        Want want = null;
        int tried = 0;
        var rules=new ArrayList<>(teen_pro_YT_RULES);
        rules.sort(Comparator.comparingInt(r->hungry && r.kind()==ColonyBlockKind.FARMER?0:
                raids && (r.kind()==ColonyBlockKind.GUARD_TOWER || r.kind()==ColonyBlockKind.COMBAT_ACADEMY)?1:
                remote!=null && r.kind()==ColonyBlockKind.WAREHOUSE?2:3));
        for (Rule rule : rules) {
            boolean wanted = hungry && rule.kind()==ColonyBlockKind.FARMER
                    || raids && (rule.kind()==ColonyBlockKind.GUARD_TOWER || rule.kind()==ColonyBlockKind.COMBAT_ACADEMY)
                    || population >= rule.population() || rule.kind() == ColonyBlockKind.INFIRMARY && sick && have.containsKey(ColonyBlockKind.BUILDER_HUT);
            int needed = !wanted ? 0 : rule.residentsEach() > 0 ? population / rule.residentsEach() + 1 : 1;
            if (remote!=null && rule.kind()==ColonyBlockKind.WAREHOUSE) needed=2;
            if (hungry && rule.kind()==ColonyBlockKind.FARMER && population>=8) needed=2;
            if (have.getOrDefault(rule.kind(), 0) >= needed) continue;
            if (tried++ >= teen_pro_YT_TRIED_KINDS && hall.provisions() == null) break;
            List<String> missing = new ArrayList<>();
            List<Pick> picks = acquire(level, colonyId, rule.kind(), missing);
            if (picks == null) {
                if (want == null) want = new Want(rule.kind(), RichText.of("screen.colonyloom.mayor.missing", list(missing)));
                continue;
            }
            Spot spot = find(level,colony,rule.kind()==ColonyBlockKind.WAREHOUSE && remote!=null ? remote:hall.origin(),rule.kind());
            if (spot == null) {
                if (want == null) want = new Want(rule.kind(), RichText.key("screen.colonyloom.mayor.no_room"));
                continue;
            }
            if (!place(level, colonyId, mayor, rule.kind(), spot, picks)) continue;
            teen_pro_YT_wants.put(colonyId, new Want(rule.kind(), RichText.key("screen.colonyloom.mayor.building")));
            return;
        }
        if ((want == null || hall.provisions() != null) && order(level, colonyId, mayor, hall, ColonyBlockKind.TOWN_HALL)) return;
        if (want == null) teen_pro_YT_wants.remove(colonyId);
        else teen_pro_YT_wants.put(colonyId, want);
    }

    private boolean order(ServerLevel level, UUID colonyId, LifeState mayor, ColonyBlockEntity hut, ColonyBlockKind kind) {
        if (hut.stage() != ColonyBlockEntity.teen_pro_YT_IDLE || teen_pro_YT_service.sites().conflict(level, hut) != null) return false;
        if (!teen_pro_YT_service.sites().order(level, hut)) return false;
        teen_pro_YT_wants.put(colonyId, new Want(kind, RichText.key("screen.colonyloom.mayor.building")));
        record(colonyId, RichText.of("colonyloom.journal.mayor_ordered", RichText.literal(mayor.fullName()), RichText.key("block.colonyloom." + kind.id())), mayor.citizenId());
        return true;
    }

    private boolean hire(UUID colonyId, LifeState mayor, List<ColonyBlockEntity> huts) {
        List<CitizenRecord> citizens = teen_pro_YT_service.registry().citizens(colonyId);
        for (ColonyBlockEntity hut : huts) {
            var kind=ColonySites.kind(hut.getBlockState());
            String profession=kind.profession();
            if (profession==null || !hut.staff().isEmpty() || hut.stage()!=ColonyBlockEntity.teen_pro_YT_DONE
                    && kind!=ColonyBlockKind.BUILDER_HUT) continue;
            var skill=ColonyBuildings.aptitude(kind);
            CitizenRecord free=null;
            int best=-1;
            for (var candidate:citizens) {
                if (candidate.lifecycle()!=CitizenRecord.Lifecycle.ALIVE || candidate.professionId()!=null
                        || candidate.assignedWorkId()!=null) continue;
                var state=teen_pro_YT_service.life().byBody(candidate.citizenId());
                if (state==null || state.child() || state.deceased() || state.citizenId().equals(mayor.citizenId())) continue;
                if (state.level(skill)>best) {free=candidate;best=state.level(skill);}
            }
            if (free==null) {
                if (kind==ColonyBlockKind.FARMER && teen_pro_YT_service.minds().famine(colonyId)
                        && Campaign.npc(teen_pro_YT_service,teen_pro_YT_service.colony(colonyId))) {
                    for (var citizen:citizens) {
                        var status=teen_pro_YT_service.life().byBody(citizen.citizenId());
                        if (status==null || status.child() || status.deceased() || status.citizenId().equals(mayor.citizenId())
                                || citizen.assignedWorkId()!=null || citizen.workplaceId()!=null || citizen.professionId()==null
                                || teen_pro_YT_service.job(status.citizenId())!=null
                                || ColonyBlockKind.BUILDER_HUT.profession().equals(citizen.professionId())
                                || profession.equals(citizen.professionId())) continue;
                        if (!teen_pro_YT_service.retrainFarmer(colonyId,citizen.citizenId())) continue;
                        for (var old:huts) if (old!=hut) old.assign(citizen.citizenId(),false);
                        hut.assign(citizen.citizenId(),true);
                        teen_pro_YT_service.jobs().changed();
                        return true;
                    }
                }
                return false;
            }
            if (!teen_pro_YT_service.fillVacancy(colonyId,free.citizenId(),profession)) continue;
            CitizenRecord after = teen_pro_YT_service.registry().findCitizen(free.citizenId()).orElse(null);
            if (after == null || !profession.equals(after.professionId())) {
                continue;
            }
            hut.assign(free.citizenId(),true);
            teen_pro_YT_service.jobs().changed();
            LifeState hired = teen_pro_YT_service.life().byBody(free.citizenId());
            record(colonyId, RichText.of("colonyloom.journal.mayor_hired", RichText.literal(mayor.fullName()),
                    hired == null ? "?" : RichText.literal(hired.fullName()), LifeCards.profession(profession)), mayor.citizenId());
            return true;
        }
        return false;
    }

    private List<Pick> acquire(ServerLevel level, UUID colonyId, ColonyBlockKind kind, List<String> missing) {
        if (teen_pro_YT_service.sites().settings().freeMaterials()) return List.of();
        Block block = ColonyBlocks.block(kind);
        if (block == null) return null;
        Item ready = block.asItem();
        List<Container> containers = teen_pro_YT_service.sites().containers(level, colonyId);
        for (Container container : containers)
            for (int slot = 0; slot < container.getContainerSize(); slot++)
                if (container.getItem(slot).is(ready)) return List.of(new Pick(container, slot));
        containers.removeIf(container -> container instanceof net.minecraft.world.SimpleContainer);
        RecipeHolder<?> recipe = teen_pro_YT_server.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(ColonyMaterials.teen_pro_YT_NAMESPACE, kind.id())).orElse(null);
        if (recipe == null) {
            missing.add(RichText.key("block.colonyloom." + kind.id()));
            return null;
        }
        List<Pick> picks = new ArrayList<>();
        Map<Pick, Integer> used = new HashMap<>();
        for (Ingredient ingredient : recipe.value().getIngredients()) {
            if (ingredient.isEmpty()) continue;
            Pick found = null;
            search:
            for (Container container : containers) {
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    ItemStack stack = container.getItem(slot);
                    Pick pick = new Pick(container, slot);
                    if (stack.isEmpty() || !ingredient.test(stack) || stack.getCount() <= used.getOrDefault(pick, 0)) continue;
                    found = pick;
                    break search;
                }
            }
            if (found == null) {
                ItemStack[] options = ingredient.getItems();
                String name = options.length == 0 ? "?" : RichText.key(options[0].getDescriptionId());
                if (!missing.contains(name)) missing.add(name);
                continue;
            }
            used.merge(found, 1, Integer::sum);
            picks.add(found);
        }
        return missing.isEmpty() ? picks : null;
    }

    private static String list(List<String> names) {
        if (names.isEmpty()) return "?";
        List<String> shown = names.size() > teen_pro_YT_NAMED ? names.subList(0, teen_pro_YT_NAMED) : names;
        for (String name : shown) if (!name.startsWith("#") || !name.substring(1).matches("[a-z0-9_.]{1,128}")) return "?";
        return RichText.nested(RichText.of("screen.colonyloom.list." + shown.size(), shown.toArray(String[]::new)));
    }

    private Spot find(ServerLevel level, ColonyRuntime colony, BlockPos hall, ColonyBlockKind kind) {
        BuildPlan plan = kind.plan();
        Territory territory = colony.territory();
        List<ColonySites.Box> taken = new ArrayList<>();
        for (ColonyBlockEntity hut : ColonyBlocks.loaded(level)) {
            BlockState state = hut.getBlockState();
            ColonyBlockKind other = ColonySites.kind(state);
            if (other != null) taken.add(ColonySites.box(hut.origin(), ColonySites.turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), other.plan(), 1));
        }
        int cursor = teen_pro_YT_cursors.getOrDefault(colony.colonyId(), 0);
        Spot found = null;
        for (int tries = 0; tries < teen_pro_YT_CANDIDATES && found == null; tries++, cursor++) {
            int[] offset = teen_pro_YT_OFFSETS.get(Math.floorMod(cursor, teen_pro_YT_OFFSETS.size()));
            int x = hall.getX() + offset[0], z = hall.getZ() + offset[1];
            if (x < territory.minX() || x > territory.maxX() || z < territory.minZ() || z > territory.maxZ() || !level.isLoaded(new BlockPos(x, hall.getY(), z))) continue;
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (Math.abs(pos.getY() - hall.getY()) > 12 || level.isOutsideBuildHeight(pos.above(Renovation.maxY(plan) + 1))) continue;
            int dx = hall.getX() - x, dz = hall.getZ() - z;
            Direction facing = Math.abs(dx) >= Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
            ColonySites.Box box = ColonySites.box(pos, ColonySites.turns(facing), plan, 1);
            if (box.minX() < territory.minX() || box.maxX() > territory.maxX() || box.minZ() < territory.minZ() || box.maxZ() > territory.maxZ()) continue;
            boolean free = true;
            for (ColonySites.Box other : taken) if (box.touches(other, teen_pro_YT_GAP)) { free = false; break; }
            if (free && flat(level, box, pos.getY())) {
                BlockPos inside=ColonySites.controlAt(pos,facing,kind);
                if (level.getBlockState(inside).canBeReplaced() && level.getFluidState(inside).isEmpty()) found=new Spot(pos,facing);
            }
        }
        teen_pro_YT_cursors.put(colony.colonyId(), Math.floorMod(cursor, teen_pro_YT_OFFSETS.size()));
        return found;
    }

    private static boolean flat(ServerLevel level, ColonySites.Box box, int y) {
        for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            BlockPos column = new BlockPos(x, y, z);
            if (!level.isLoaded(column)) return false;
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(surface - y) > 1 || !level.getFluidState(new BlockPos(x, surface - 1, z)).isEmpty()) return false;
        }
        return true;
    }

    private boolean place(ServerLevel level, UUID colonyId, LifeState mayor, ColonyBlockKind kind, Spot spot, List<Pick> picks) {
        Block block = ColonyBlocks.block(kind);
        if (block == null) return false;
        BlockPos control=ColonySites.controlAt(spot.pos(),spot.facing(),kind);
        if (!level.isLoaded(control) || !level.getFluidState(control).isEmpty()
                || !level.getEntities(null,new net.minecraft.world.phys.AABB(control)).isEmpty()) return false;
        BlockState before=level.getBlockState(control);
        if (!before.canBeReplaced() || !level.setBlock(control,block.defaultBlockState()
                .setValue(ColonyBlock.teen_pro_YT_FACING,spot.facing()),Block.UPDATE_ALL)) return false;
        if (!(level.getBlockEntity(control) instanceof ColonyBlockEntity hut)) {
            level.setBlockAndUpdate(control,before);
            return false;
        }
        hut.anchor(spot.pos());
        for (Pick pick : picks) {
            pick.container().removeItem(pick.slot(), 1);
            pick.container().setChanged();
        }
        hut.colony(colonyId);
        teen_pro_YT_service.sites().order(level, hut);
        String name = RichText.key("block.colonyloom." + kind.id());
        record(colonyId, RichText.of("colonyloom.journal.mayor_planned", RichText.literal(mayor.fullName()), name), mayor.citizenId());
        teen_pro_YT_service.speak(mayor.citizenId(), RichText.of("colonyloom.speech.mayor_plan", name));
        return true;
    }

    private void record(UUID colonyId, String text, UUID subject) {
        teen_pro_YT_service.life().record(colonyId, teen_pro_YT_service.gameTime(), Journal.Category.EVENT, text, subject);
    }
}

