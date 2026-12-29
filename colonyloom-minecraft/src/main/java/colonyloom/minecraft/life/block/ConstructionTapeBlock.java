package colonyloom.minecraft.life.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ConstructionTapeBlock extends Block {
    public static final MapCodec<ConstructionTapeBlock> teen_pro_YT_CODEC = simpleCodec(ConstructionTapeBlock::new);
    public static final BooleanProperty teen_pro_YT_NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty teen_pro_YT_EAST = BlockStateProperties.EAST;
    public static final BooleanProperty teen_pro_YT_SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty teen_pro_YT_WEST = BlockStateProperties.WEST;
    private static final VoxelShape teen_pro_YT_SHAPE = Block.box(5, 0, 5, 11, 13, 11);

    public ConstructionTapeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(teen_pro_YT_NORTH, false).setValue(teen_pro_YT_EAST, false)
                .setValue(teen_pro_YT_SOUTH, false).setValue(teen_pro_YT_WEST, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() { return teen_pro_YT_CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(teen_pro_YT_NORTH, teen_pro_YT_EAST, teen_pro_YT_SOUTH, teen_pro_YT_WEST);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return teen_pro_YT_SHAPE; }

    public static BlockState connect(BlockState state, Direction direction) {
        return switch (direction) {
            case NORTH -> state.setValue(teen_pro_YT_NORTH, true);
            case EAST -> state.setValue(teen_pro_YT_EAST, true);
            case SOUTH -> state.setValue(teen_pro_YT_SOUTH, true);
            case WEST -> state.setValue(teen_pro_YT_WEST, true);
            default -> state;
        };
    }
}
