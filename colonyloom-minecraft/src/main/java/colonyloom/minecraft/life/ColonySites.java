package colonyloom.minecraft.life;

import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.structure.BuildCell;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.Journal;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.Records.Activity;
import colonyloom.gameplay.life.Job;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import colonyloom.minecraft.life.block.ConstructionTapeBlock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

public final class ColonySites {
    public record Settings(int ticksPerBlock, boolean freeMaterials, boolean mayor, int mayorInterval) {
        public Settings {
            ticksPerBlock = Math.max(1, Math.min(200, ticksPerBlock));
            mayorInterval = Math.max(20, Math.min(12_000, mayorInterval));
        }

        public static Settings defaults() { return new Settings(10, false, true, 200); }
    }

    public record Status(int stage, int done, int total, int skipped, BuildMaterial missing, Map<BuildMaterial, Integer> needed, Map<BuildMaterial, Integer> stock) {}

    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(BlockPos pos) {
            return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }

        public boolean touches(Box other, int margin) {
            return minX - margin <= other.maxX && maxX + margin >= other.minX && minZ - margin <= other.maxZ && maxZ + margin >= other.minZ;
        }
    }

    record Site(ServerLevel level, BlockPos pos, UUID colony, long ordered, Job job) {}

    private record Supply(Container container, int slot, ItemStack stack) {
        void take() {
            if (container == null) return;
            container.removeItem(slot, 1);
            container.setChanged();
        }
    }

    private record Stores(long tick, List<BlockPos> positions) {}

    static final Direction[] teen_pro_YT_HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    static final int teen_pro_YT_SKIPS = 256;
    static final int teen_pro_YT_CREW = 6;
    static final int teen_pro_YT_REFRESH = 20;
    static final int teen_pro_YT_STORE_REFRESH = 100;
    static final int teen_pro_YT_STORE_MARGIN = 2;
    static final int teen_pro_YT_STORES = 64;
    static final int teen_pro_YT_TAPE_REACH = 2;
    static final int teen_pro_YT_PATIENCE = 40;
    static final int teen_pro_YT_COMPLAIN_EVERY = 600;
    static final int teen_pro_YT_NOTICE_RANGE = 48;
    static final float teen_pro_YT_CLEAR_HARDNESS = 3.0F;

    private final MinecraftLifeService teen_pro_YT_service;
    private final MinecraftServer teen_pro_YT_server;
    private final Map<UUID, Site> teen_pro_YT_current = new HashMap<>();
    private final Map<UUID, Stores> teen_pro_YT_stores = new HashMap<>();
    private final Map<UUID, BlockPos> teen_pro_YT_spots = new HashMap<>();
    private final Map<UUID, Long> teen_pro_YT_complaints = new HashMap<>();
    private volatile Settings teen_pro_YT_settings = Settings.defaults();
    private boolean teen_pro_YT_dirty = true;
    private long teen_pro_YT_tick;

    ColonySites(MinecraftLifeService service, MinecraftServer server) {
        teen_pro_YT_service = service;
        teen_pro_YT_server = server;
    }

    public Settings settings() { return teen_pro_YT_settings; }

    public void settings(Settings settings) { if (settings != null) teen_pro_YT_settings = settings; }

    public static int turns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    public static Direction direction(int facing, int turns) { return teen_pro_YT_HORIZONTAL[Math.floorMod(facing + turns, 4)]; }

    public static BlockPos world(BlockPos hut, int turns, int x, int y, int z) {
        return new BlockPos(hut.getX() + BuildPlan.rotateX(x, z, turns), hut.getY() + y, hut.getZ() + BuildPlan.rotateZ(x, z, turns));
    }

    public static Box box(BlockPos hut, int turns, BuildPlan plan, int margin) {
        BlockPos a = world(hut, turns, plan.minX() - margin, -1 - margin, plan.minZ() - margin);
        BlockPos b = world(hut, turns, plan.maxX() + margin, plan.maxY() + margin, plan.maxZ() + margin);
        return new Box(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), b.getY(), Math.max(a.getZ(), b.getZ()));
    }

    public static ColonyBlockKind kind(BlockState state) { return state.getBlock() instanceof ColonyBlock block ? block.kind() : null; }

    void tick(long tick) {
        teen_pro_YT_tick = tick;
        if (teen_pro_YT_dirty || tick % teen_pro_YT_REFRESH == 0) refresh();
        if (teen_pro_YT_current.isEmpty() || tick % teen_pro_YT_settings.ticksPerBlock() != 0) return;
        Map<UUID, List<LifeState>> crews = new HashMap<>();
        for (LifeState state : teen_pro_YT_service.life().states()) {
            Activity activity = state.activity();
            if (state.deceased() || activity == null || !activity.performing() || !LifeIds.teen_pro_YT_WORK_SITE.equals(activity.activityId())) continue;
            if (teen_pro_YT_current.containsKey(state.colonyId())) crews.computeIfAbsent(state.colonyId(), ignored -> new ArrayList<>()).add(state);
        }
        for (Map.Entry<UUID, List<LifeState>> crew : crews.entrySet()) {
            Site site = teen_pro_YT_current.get(crew.getKey());
            if (site == null || !site.level().isLoaded(site.pos()) || !(site.level().getBlockEntity(site.pos()) instanceof ColonyBlockEntity entity)
                    || entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING) {
                teen_pro_YT_dirty = true;
                continue;
            }
            int worked = 0;
            for (LifeState builder : crew.getValue()) {
                if (worked++ >= teen_pro_YT_CREW) break;
                int actions = 1 + builder.level(Skill.CONSTRUCTION) / 8;
                boolean finished = false;
                for (int i = 0; i < actions && !finished; i++) finished = act(site, entity, builder);
                if (finished) {
                    complete(site, entity);
                    break;
                }
            }
        }
    }

    private void refresh() {
        teen_pro_YT_dirty = false;
        teen_pro_YT_current.clear();
        for (ServerLevel level : teen_pro_YT_server.getAllLevels()) {
            for (ColonyBlockEntity entity : ColonyBlocks.loaded(level)) {
                if (entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING || entity.colony() == null) continue;
                Site known = teen_pro_YT_current.get(entity.colony());
                BlockPos pos = entity.getBlockPos();
                if (known != null && (known.ordered() < entity.ordered() || known.ordered() == entity.ordered() && known.pos().asLong() <= pos.asLong())) continue;
                BlockState state = entity.getBlockState();
                if (kind(state) == null) continue;
                BlockPos stand = stand(level, entity.origin(), state.getValue(ColonyBlock.teen_pro_YT_FACING));
                teen_pro_YT_current.put(entity.colony(), new Site(level, pos.immutable(), entity.colony(), entity.ordered(),
                        new Job(LifeIds.teen_pro_YT_WORK_SITE, new WorldPosition(level.dimension().location().toString(), stand.getX(), stand.getY(), stand.getZ()))));
            }
        }
        teen_pro_YT_spots.keySet().retainAll(teen_pro_YT_current.keySet());
    }

    static BlockPos stand(ServerLevel level, BlockPos hut, Direction facing) {
        BlockPos front = hut.relative(facing);
        BlockPos[] options = {front, front.relative(facing.getClockWise()), front.relative(facing.getCounterClockWise()), front.relative(facing)};
        for (BlockPos option : options) for (int dy = 0; dy >= -2; dy--) {
            BlockPos feet = option.above(dy);
            if (ColonyFounding.standable(level, feet)) return feet;
        }
        return front;
    }

    Job job(UUID colonyId) {
        Site site = colonyId == null ? null : teen_pro_YT_current.get(colonyId);
        return site == null ? null : site.job();
    }

    BlockPos spot(UUID colonyId) { return colonyId == null ? null : teen_pro_YT_spots.get(colonyId); }

    BlockPos approach(UUID colonyId) {
        Site site = colonyId == null ? null : teen_pro_YT_current.get(colonyId);
        BlockPos spot = site == null ? null : teen_pro_YT_spots.get(colonyId);
        if (spot == null || !site.level().isLoaded(site.pos())) return null;
        BlockState state = site.level().getBlockState(site.pos());
        ColonyBlockKind kind = kind(state);
        if (kind == null) return null;
        int turns = turns(state.getValue(ColonyBlock.teen_pro_YT_FACING));
        BlockPos best = null;
        long bestDistance = Long.MAX_VALUE;
        if (!(site.level().getBlockEntity(site.pos()) instanceof ColonyBlockEntity anchor)) return null;
        for (int[] cell : kind.plan().ring()) {
            BlockPos base = world(anchor.origin(), turns, cell[0], 0, cell[1]);
            long dx = base.getX() - spot.getX(), dz = base.getZ() - spot.getZ(), distance = dx * dx + dz * dz;
            if (distance >= bestDistance) continue;
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos feet = base.above(dy);
                if (!ColonyFounding.standable(site.level(), feet)) continue;
                best = feet;
                bestDistance = distance;
                break;
            }
        }
        return best;
    }

    public BlockPos current(UUID colonyId) {
        Site site = colonyId == null ? null : teen_pro_YT_current.get(colonyId);
        return site == null ? null : site.pos();
    }

    public boolean order(ServerLevel level, ColonyBlockEntity entity) {
        BlockState state = entity.getBlockState();
        ColonyBlockKind kind = kind(state);
        if (kind == null || entity.colony() == null || entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING) return false;
        entity.order(level.getGameTime());
        tape(level, entity.origin(), turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan());
        teen_pro_YT_dirty = true;
        return true;
    }

    public ColonyBlockKind conflict(ServerLevel level, ColonyBlockEntity entity) {
        BlockState state = entity.getBlockState();
        ColonyBlockKind kind = kind(state);
        if (kind == null) return null;
        Box own = box(entity.origin(), turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan(), 0);
        for (ColonyBlockEntity other : ColonyBlocks.loaded(level)) {
            if (other == entity) continue;
            BlockState otherState = other.getBlockState();
            ColonyBlockKind otherKind = kind(otherState);
            if (otherKind == null) continue;
            if (own.contains(other.getBlockPos())) return otherKind;
            if (other.stage() == ColonyBlockEntity.teen_pro_YT_IDLE) continue;
            if (own.touches(box(other.origin(), turns(otherState.getValue(ColonyBlock.teen_pro_YT_FACING)), otherKind.plan(), 0), 0)) return otherKind;
        }
        return null;
    }

    public boolean cancel(ServerLevel level, ColonyBlockEntity entity) {
        if (entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING) return false;
        entity.stage(ColonyBlockEntity.teen_pro_YT_IDLE);
        untape(level, entity);
        teen_pro_YT_dirty = true;
        return true;
    }

    public void removed(ServerLevel level, ColonyBlockEntity entity) {
        if (kind(entity.getBlockState())==ColonyBlockKind.TOWN_HALL && level==level.getServer().overworld())
            Ruins.of(level).remove(entity.getBlockPos());
        untape(level, entity);
        teen_pro_YT_dirty = true;
    }

    private static void untape(ServerLevel level, ColonyBlockEntity entity) {
        BlockState state = entity.getBlockState();
        ColonyBlockKind kind = kind(state);
        if (kind != null) untape(level, entity.origin(), turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan());
    }

    static void tape(ServerLevel level, BlockPos hut, int turns, BuildPlan plan) {
        Block tape = ColonyBlocks.tape();
        if (tape == null) return;
        List<int[]> ring = plan.ring();
        BlockPos[] spots = new BlockPos[ring.size()];
        for (int i = 0; i < spots.length; i++) spots[i] = tapeSpot(level, world(hut, turns, ring.get(i)[0], 0, ring.get(i)[1]), tape);
        for (int i = 0; i < spots.length; i++) {
            if (spots[i] == null) continue;
            BlockState state = tape.defaultBlockState();
            for (int step = -1; step <= 1; step += 2) {
                BlockPos other = spots[Math.floorMod(i + step, spots.length)];
                if (other == null) continue;
                int dx = Integer.signum(other.getX() - spots[i].getX()), dz = Integer.signum(other.getZ() - spots[i].getZ());
                state = ConstructionTapeBlock.connect(state, dx > 0 ? Direction.EAST : dx < 0 ? Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH);
            }
            level.setBlock(spots[i], state, Block.UPDATE_CLIENTS);
        }
    }

    private static BlockPos tapeSpot(ServerLevel level, BlockPos base, Block tape) {
        if (!level.isLoaded(base)) return null;
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            BlockPos pos = base.above(dy);
            BlockState state = level.getBlockState(pos);
            if (!state.is(tape) && !(state.canBeReplaced() && state.getFluidState().isEmpty())) continue;
            BlockState below = level.getBlockState(pos.below());
            if (!below.canBeReplaced() && !below.is(tape)) return pos;
        }
        return null;
    }

    static void untape(ServerLevel level, BlockPos hut, int turns, BuildPlan plan) {
        Block tape = ColonyBlocks.tape();
        if (tape == null) return;
        for (int[] cell : plan.ring()) {
            BlockPos base = world(hut, turns, cell[0], 0, cell[1]);
            if (!level.isLoaded(base)) continue;
            for (int dy = -teen_pro_YT_TAPE_REACH; dy <= teen_pro_YT_TAPE_REACH; dy++) {
                BlockPos pos = base.above(dy);
                if (level.getBlockState(pos).is(tape)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static boolean clearable(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.hasBlockEntity() || state.getBlock() instanceof ColonyBlock || !state.getFluidState().isEmpty()) return false;
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= teen_pro_YT_CLEAR_HARDNESS;
    }

    private static boolean crowded(ServerLevel level, BlockPos pos, BlockState placed) {
        return !placed.getCollisionShape(level, pos).isEmpty() && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty();
    }

    private boolean act(Site site, ColonyBlockEntity entity, LifeState builder) {
        ServerLevel level = site.level();
        BlockPos hut = entity.origin();
        BlockState hutState = entity.getBlockState();
        ColonyBlockKind kind = kind(hutState);
        if (kind == null) return false;
        int turns = turns(hutState.getValue(ColonyBlock.teen_pro_YT_FACING));
        List<BuildCell> cells = kind.plan().cells();
        int index = entity.progress();
        for (int skips = 0; index < cells.size() && skips < teen_pro_YT_SKIPS; skips++) {
            BuildCell cell = cells.get(index);
            BlockPos pos = world(hut, turns, cell.x(), cell.y(), cell.z());
            if (!level.isLoaded(pos)) break;
            if (pos.equals(entity.getBlockPos()) || level.isOutsideBuildHeight(pos)) { index++; continue; }
            BlockState state = level.getBlockState(pos);
            BuildMaterial material = cell.material();
            if (material == BuildMaterial.CLEAR) {
                index++;
                BuildMaterial planned = kind.plan().at(cell.x(), cell.y(), cell.z());
                if (planned != null && ColonyMaterials.matches(planned, state) || state.is(BlockTags.CROPS) || !clearable(level, pos, state)) continue;
                level.destroyBlock(pos, true);
                return worked(site, entity, builder, pos, index, cells.size());
            }
            if (ColonyMaterials.matches(material, state)) { index++; continue; }
            if (!state.canBeReplaced()) {
                if (clearable(level, pos, state)) {
                    level.destroyBlock(pos, true);
                    return worked(site, entity, builder, pos, index, cells.size());
                }
                entity.skip();
                index++;
                continue;
            }
            Direction direction = direction(cell.facing(), turns);
            BlockPos head = material == BuildMaterial.BED ? pos.relative(direction) : null;
            if (head != null) {
                BlockState headState = level.getBlockState(head);
                if (!headState.canBeReplaced()) {
                    if (clearable(level, head, headState)) {
                        level.destroyBlock(head, true);
                        return worked(site, entity, builder, head, index, cells.size());
                    }
                    entity.skip();
                    index++;
                    continue;
                }
            }
            Supply supply = supply(site, entity, material);
            if (supply == null) {
                entity.progress(index);
                entity.missing(material.id());
                complain(builder, material);
                return false;
            }
            BlockState placed = ColonyMaterials.state(supply.stack(), direction);
            if (placed != null && head != null) placed = placed.hasProperty(BedBlock.PART) ? placed.setValue(BedBlock.PART, BedPart.FOOT) : null;
            if (placed == null || !placed.canSurvive(level, pos)) {
                entity.skip();
                index++;
                continue;
            }
            if (crowded(level, pos, placed) || head != null && crowded(level, head, placed)) {
                entity.progress(index);
                if (entity.patient(teen_pro_YT_PATIENCE)) return false;
                entity.skip();
                index++;
                continue;
            }
            supply.take();
            entity.chosen(material.id(), ColonyMaterials.id(supply.stack()));
            if (material == BuildMaterial.STAIRS || material == BuildMaterial.FENCE) placed = Block.updateFromNeighbourShapes(placed, level, pos);
            level.setBlock(pos, placed, Block.UPDATE_ALL);
            if (head != null) level.setBlock(head, placed.setValue(BedBlock.PART, BedPart.HEAD), Block.UPDATE_ALL);
            level.playSound(null, pos, placed.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.9F, 0.85F);
            entity.missing(null);
            builder.xp(Skill.CONSTRUCTION, builder.xp(Skill.CONSTRUCTION) + 1);
            return worked(site, entity, builder, pos, index + 1, cells.size());
        }
        entity.progress(index);
        return index >= cells.size();
    }

    private boolean worked(Site site, ColonyBlockEntity entity, LifeState builder, BlockPos pos, int index, int total) {
        entity.progress(index);
        entity.rested();
        teen_pro_YT_spots.put(site.colony(), pos.immutable());
        Entity body = teen_pro_YT_service.entity(builder.citizenId());
        if (body instanceof LivingEntity living) {
            living.swing(InteractionHand.MAIN_HAND);
            if (living instanceof Mob mob) mob.getLookControl().setLookAt(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        }
        return index >= total;
    }

    private void complain(LifeState builder, BuildMaterial material) {
        Long last = teen_pro_YT_complaints.get(builder.colonyId());
        if (last != null && teen_pro_YT_tick - last < teen_pro_YT_COMPLAIN_EVERY) return;
        teen_pro_YT_complaints.put(builder.colonyId(), teen_pro_YT_tick);
        teen_pro_YT_service.speak(builder.citizenId(), RichText.of("colonyloom.speech.site_missing", RichText.key(ColonyMaterials.key(material))));
    }

    public static BlockPos planOrigin(BlockPos control,Direction facing,ColonyBlockKind kind) {
        var cell=kind.plan().control();
        return world(control,turns(facing),-cell.x(),0,-cell.z());
    }

    static BlockPos controlAt(BlockPos origin,Direction facing,ColonyBlockKind kind) {
        var cell=kind.plan().control();
        return world(origin,turns(facing),cell.x(),0,cell.z());
    }

    private void complete(Site site, ColonyBlockEntity entity) {
        ServerLevel level = site.level();
        ColonyBlockKind kind = kind(entity.getBlockState());
        entity.stage(ColonyBlockEntity.teen_pro_YT_DONE);
        untape(level, entity);
        teen_pro_YT_dirty = true;
        teen_pro_YT_spots.remove(site.colony());
        if (kind == null) return;
        String name = "block.colonyloom." + kind.id();
        teen_pro_YT_service.life().record(site.colony(), teen_pro_YT_service.gameTime(), Journal.Category.EVENT, RichText.of("colonyloom.journal.built", RichText.key(name)), null);
        level.playSound(null, site.pos(), SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8F, 1.0F);
        Component message = Component.translatable("screen.colonyloom.site.finished", Component.translatable(name));
        for (ServerPlayer player : level.players())
            if (player.blockPosition().closerThan(site.pos(), teen_pro_YT_NOTICE_RANGE)) player.sendSystemMessage(message);
    }

    private Supply supply(Site site, ColonyBlockEntity entity, BuildMaterial material) {
        if (teen_pro_YT_settings.freeMaterials()) return new Supply(null, 0, new ItemStack(ColonyMaterials.free(material)));
        String preferred = entity.chosen(material.id());
        Supply fallback = null;
        for (Container container : containers(site.level(), site.colony())) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!ColonyMaterials.matches(material, stack)) continue;
                Supply found = new Supply(container, slot, stack.copyWithCount(1));
                if (preferred == null || preferred.equals(ColonyMaterials.id(stack))) return found;
                if (fallback == null) fallback = found;
            }
        }
        return fallback;
    }

    List<Container> containers(ServerLevel level, UUID colonyId) {
        Stores stores = teen_pro_YT_stores.get(colonyId);
        if (stores == null || teen_pro_YT_tick - stores.tick() >= teen_pro_YT_STORE_REFRESH || teen_pro_YT_tick < stores.tick()) {
            stores = new Stores(teen_pro_YT_tick, scan(level, colonyId));
            teen_pro_YT_stores.put(colonyId, stores);
        }
        List<Container> containers = new ArrayList<>(stores.positions().size());
        for (BlockPos pos : stores.positions())
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Container container && storage(level.getBlockEntity(pos))) containers.add(container);
        for (ColonyBlockEntity hall : ColonyBlocks.loaded(level))
            if (colonyId.equals(hall.colony()) && hall.provisions() != null) containers.add(hall.provisions());
        return containers;
    }

    public void restock(UUID colonyId) { teen_pro_YT_stores.remove(colonyId); }

    private static boolean storage(BlockEntity entity) { return entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity; }

    private static List<BlockPos> scan(ServerLevel level, UUID colonyId) {
        List<BlockPos> found = new ArrayList<>();
        for (ColonyBlockEntity entity : ColonyBlocks.loaded(level)) {
            if (!colonyId.equals(entity.colony())) continue;
            BlockState state = entity.getBlockState();
            ColonyBlockKind kind = kind(state);
            if (kind == null) continue;
            boolean source = kind.storage() || kind == ColonyBlockKind.BUILDER_HUT || kind == ColonyBlockKind.TOWN_HALL || entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING;
            if (!source) continue;
            storages(level, entity.origin(), state, found, teen_pro_YT_STORES);
            if (found.size() >= teen_pro_YT_STORES) break;
        }
        return found;
    }

    static void storages(ServerLevel level, BlockPos hut, BlockState state, List<BlockPos> found, int limit) {
        ColonyBlockKind kind = kind(state);
        if (kind == null) return;
        Box box = box(hut, turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan(), teen_pro_YT_STORE_MARGIN);
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                if (found.size() >= limit) return;
                if (storage(entry.getValue()) && box.contains(entry.getKey()) && !found.contains(entry.getKey())) found.add(entry.getKey().immutable());
            }
        }
    }

    public Status status(ServerLevel level, ColonyBlockEntity entity) {
        ColonyBlockKind kind = kind(entity.getBlockState());
        if (kind == null) return new Status(entity.stage(), 0, 0, 0, null, Map.of(), Map.of());
        BuildPlan plan = kind.plan();
        int from = entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING ? entity.progress() : 0;
        Map<BuildMaterial, Integer> needed = entity.stage() == ColonyBlockEntity.teen_pro_YT_DONE ? Map.of() : plan.materials(from);
        Map<BuildMaterial, Integer> stock = new EnumMap<>(BuildMaterial.class);
        if (!needed.isEmpty() && entity.colony() != null && !teen_pro_YT_settings.freeMaterials()) {
            for (Container container : containers(level, entity.colony())) {
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    ItemStack stack = container.getItem(slot);
                    if (stack.isEmpty()) continue;
                    for (BuildMaterial material : needed.keySet())
                        if (ColonyMaterials.matches(material, stack)) stock.merge(material, stack.getCount(), Integer::sum);
                }
            }
        }
        BuildMaterial missing = null;
        if (entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING && entity.missing() != null)
            for (BuildMaterial material : BuildMaterial.values()) if (material.id().equals(entity.missing())) missing = material;
        int done = entity.stage() == ColonyBlockEntity.teen_pro_YT_DONE ? plan.blocks() : plan.blocksBefore(from);
        return new Status(entity.stage(), done, plan.blocks(), entity.skipped(), missing, needed, stock);
    }
}
