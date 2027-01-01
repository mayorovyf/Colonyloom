package colonyloom.minecraft.life.block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ColonyBlocks {
    public interface Hooks {
        void used(ServerLevel level, BlockPos pos, ServerPlayer player, ColonyBlockKind kind);

        default void removed(ServerLevel level, BlockPos pos, ColonyBlockKind kind, ColonyBlockEntity entity) {}
    }

    private static final Hooks teen_pro_YT_NONE = (level, pos, player, kind) -> {};
    private static final Map<Level, Set<BlockPos>> teen_pro_YT_LOADED = new WeakHashMap<>();
    private static volatile Hooks teen_pro_YT_hooks = teen_pro_YT_NONE;
    private static volatile Supplier<BlockEntityType<ColonyBlockEntity>> teen_pro_YT_type;
    private static volatile Supplier<? extends Block> teen_pro_YT_tape;
    private static volatile Map<ColonyBlockKind, Supplier<? extends Block>> teen_pro_YT_blocks = Map.of();

    private ColonyBlocks() {}
    public static Supplier<? extends Block> rig;

    public static void install(Supplier<BlockEntityType<ColonyBlockEntity>> type) {
        teen_pro_YT_type = Objects.requireNonNull(type);
    }

    public static void install(Supplier<? extends Block> tape, Map<ColonyBlockKind, Supplier<? extends Block>> blocks) {
        teen_pro_YT_tape = Objects.requireNonNull(tape);
        teen_pro_YT_blocks = Map.copyOf(blocks);
    }

    public static void hooks(Hooks hooks) {
        teen_pro_YT_hooks = hooks == null ? teen_pro_YT_NONE : hooks;
    }

    static Hooks hooks() { return teen_pro_YT_hooks; }

    static BlockEntityType<ColonyBlockEntity> entityType() {
        Supplier<BlockEntityType<ColonyBlockEntity>> type = teen_pro_YT_type;
        if (type == null) throw new IllegalStateException("Colony block entity type is not registered");
        return type.get();
    }

    public static Block tape() {
        Supplier<? extends Block> tape = teen_pro_YT_tape;
        return tape == null ? null : tape.get();
    }

    public static Block block(ColonyBlockKind kind) {
        Supplier<? extends Block> block = teen_pro_YT_blocks.get(kind);
        return block == null ? null : block.get();
    }

    static void track(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel) || pos == null) return;
        synchronized (teen_pro_YT_LOADED) {
            teen_pro_YT_LOADED.computeIfAbsent(level, ignored -> new HashSet<>()).add(pos.immutable());
        }
    }

    static void forget(Level level, BlockPos pos) {
        if (level == null || pos == null) return;
        synchronized (teen_pro_YT_LOADED) {
            Set<BlockPos> loaded = teen_pro_YT_LOADED.get(level);
            if (loaded != null) loaded.remove(pos);
        }
    }

    public static List<ColonyBlockEntity> loaded(ServerLevel level) {
        List<BlockPos> positions;
        synchronized (teen_pro_YT_LOADED) {
            Set<BlockPos> loaded = teen_pro_YT_LOADED.get(level);
            if (loaded == null || loaded.isEmpty()) return List.of();
            positions = new ArrayList<>(loaded);
        }
        List<ColonyBlockEntity> entities = new ArrayList<>(positions.size());
        for (BlockPos pos : positions)
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ColonyBlockEntity entity && !entity.isRemoved()) entities.add(entity);
        return entities;
    }
}
