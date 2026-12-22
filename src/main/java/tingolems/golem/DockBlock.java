package tingolems.golem;

import tingolems.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * A tin golem's home dock: a plate as thin as carpet. Placing the Tin Golem item puts down the dock with the golem
 * standing on it as a statue. A redstone signal into the dock switches the golem on; when the signal stops the golem
 * walks home and turns back into a statue. The dock drops nothing, and goes when its golem does.
 */
public class DockBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);
    private static final int GLOW = 0xFF5A3C;

    public DockBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DockBlockEntity(pos, state);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighbourPos,
            BlockState neighbourState, RandomSource random) {
        return direction == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
        if (level.isClientSide()) return;
        boolean powered = level.hasNeighborSignal(pos);
        if (powered != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_ALL);
            level.playSound(null, pos, powered ? Content.DOCK_ON.get() : Content.DOCK_OFF.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
        }
    }

    /** Spawns the golem as a statue on its new dock. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof DockBlockEntity dock)) return;
        DockOrphans.of(server).take(pos); // an entry left by an earlier dock on this spot is not about this one
        TinGolem golem = Content.TIN_GOLEM.get().create(server, EntitySpawnReason.SPAWN_ITEM_USE);
        if (golem == null) return;
        Direction facing = state.getValue(FACING);
        golem.snapTo(pos.getX() + 0.5, pos.getY() + 1 / 16.0, pos.getZ() + 0.5, facing.toYRot(), 0);
        golem.setYHeadRot(facing.toYRot());
        golem.setYBodyRot(facing.toYRot());
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null) golem.setCustomName(name);
        golem.setHome(pos);
        dock.setGolem(golem.getUUID());
        server.addFreshEntity(golem);
        level.playSound(null, pos, Content.GOLEM_PLACE.get(), SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (DockOrphans.of(level).take(pos)) level.destroyBlock(pos, false);
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(Content.TIN_GOLEM_ITEM.get());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(POWERED) && random.nextInt(6) == 0) {
            double angle = random.nextDouble() * Math.PI * 2;
            level.addParticle(new DustParticleOptions(GLOW, 0.5F), pos.getX() + 0.5 + Math.cos(angle) * 0.36, pos.getY() + 0.1,
                    pos.getZ() + 0.5 + Math.sin(angle) * 0.36, 0, 0.02, 0);
        }
    }
}
