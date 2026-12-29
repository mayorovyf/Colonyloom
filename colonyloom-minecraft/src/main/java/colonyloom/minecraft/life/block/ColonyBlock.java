package colonyloom.minecraft.life.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class ColonyBlock extends Block implements EntityBlock {
    public static final DirectionProperty teen_pro_YT_FACING = BlockStateProperties.HORIZONTAL_FACING;

    private final ColonyBlockKind teen_pro_YT_kind;
    private final MapCodec<ColonyBlock> teen_pro_YT_codec;

    public ColonyBlock(ColonyBlockKind kind, BlockBehaviour.Properties properties) {
        super(properties);
        teen_pro_YT_kind = kind;
        teen_pro_YT_codec = simpleCodec(next -> new ColonyBlock(kind, next));
        registerDefaultState(stateDefinition.any().setValue(teen_pro_YT_FACING, Direction.NORTH));
    }

    public ColonyBlockKind kind() { return teen_pro_YT_kind; }

    @Override
    protected MapCodec<? extends Block> codec() { return teen_pro_YT_codec; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(teen_pro_YT_FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(teen_pro_YT_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(teen_pro_YT_FACING, rotation.rotate(state.getValue(teen_pro_YT_FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(teen_pro_YT_FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ColonyBlockEntity(pos, state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof ColonyBlockEntity entity) {
            Containers.dropContents(level, pos, entity.basket());
            ColonyBlocks.hooks().removed(server, pos, teen_pro_YT_kind, entity);
        }
        super.onRemove(state, level, pos, next, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer serverPlayer) ColonyBlocks.hooks().used(server, pos, serverPlayer, teen_pro_YT_kind);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
