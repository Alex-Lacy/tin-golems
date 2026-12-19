package tingolems.chest;

import net.minecraft.util.TriState;
import tingolems.domain.Domain;
import tingolems.Content;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;

/**
 * A tin chest, plain or wireless. It holds 36 stacks, pairs up with another of its own kind, and carries a frame on
 * its front: an item in the frame labels the chest for that item, an empty frame leaves it a drop-off chest.
 */
public class TinChestBlock extends ChestBlock {
    /** The frame on a single chest's front, in sixteenths: left to right as you face it, and bottom to top. */
    public static final float FRAME_LEFT = 4, FRAME_RIGHT = 12, FRAME_BOTTOM = 1, FRAME_TOP = 9;

    private final boolean wireless;

    public TinChestBlock(boolean wireless, BlockBehaviour.Properties properties) {
        super(() -> Content.TIN_CHEST_BE.get(), Content.CHEST_OPEN.get(), Content.CHEST_CLOSE.get(), properties);
        this.wireless = wireless;
    }

    /** Whether retrieval blocks can read this chest. */
    public boolean wireless() {
        return wireless;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TinChestBlockEntity(pos, state);
    }

    @Override
    protected @Nullable MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return this.combine(state, level, pos, false).apply(new DoubleBlockCombiner.Combiner<ChestBlockEntity, Optional<MenuProvider>>() {
            @Override
            public Optional<MenuProvider> acceptDouble(ChestBlockEntity first, ChestBlockEntity second) {
                if (!(first instanceof TinChestBlockEntity a) || !(second instanceof TinChestBlockEntity b)) return Optional.empty();
                Container both = new CompoundContainer(a, b);
                return Optional.of(new MenuProvider() {
                    @Override
                    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                        if (a.canOpen(player) && b.canOpen(player))
                            return new TinChestMenu(Content.TIN_CHEST_DOUBLE_MENU.get(), id, inventory, both, TinChestMenu.DOUBLE_ROWS);
                        if (!player.isSpectator()) {
                            Direction side = ChestBlock.getConnectedDirection(a.getBlockState());
                            Vec3 between = Vec3.atCenterOf(a.getBlockPos()).add(side.getStepX() / 2.0, 0.0, side.getStepZ() / 2.0);
                            BaseContainerBlockEntity.sendChestLockedNotifications(between, player, this.getDisplayName());
                        }
                        return null;
                    }

                    @Override
                    public Component getDisplayName() {
                        if (a.hasCustomName()) return a.getDisplayName();
                        if (b.hasCustomName()) return b.getDisplayName();
                        return Component.translatable(wireless ? "container.tingolems.wireless_tin_chest_double" : "container.tingolems.tin_chest_double");
                    }
                });
            }

            @Override
            public Optional<MenuProvider> acceptSingle(ChestBlockEntity single) {
                return Optional.of(single);
            }

            @Override
            public Optional<MenuProvider> acceptNone() {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Sneaking with an empty hand on a labeled frame takes the label back out. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive() && onFrame(state, pos, hit) && level.getBlockEntity(pos) instanceof TinChestBlockEntity chest && chest.isLabeled()) {
            if (level instanceof ServerLevel) {
                if (!Domain.mayUse(level, pos, player)) return InteractionResult.FAIL;
                ItemStack label = chest.takeLabel();
                player.getInventory().placeItemBackInInventory(label, net.minecraft.util.Prediction.SERVER_ONLY);
                player.sendOverlayMessage(Component.translatable("message.tingolems.label.removed"));
            }
            return InteractionResult.SUCCESS;
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    /**
     * Sneaking with an item on the frame puts one of it in as the label; a label already there comes back.
     *
     * <p>This listens at low priority, after any mod that protects land has had its say: a click that mod cancelled
     * never gets here, and one whose use of the block it denied is left alone. Dominion is also asked directly, so
     * the rule doesn't hang on the order listeners run in.
     */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (event.getUseBlock() == TriState.FALSE || player.isSpectator()) return;
        if (!player.isSecondaryUseActive() || event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack held = event.getItemStack();
        if (held.isEmpty()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof TinChestBlock) || !onFrame(state, pos, event.getHitVec())) return;
        if (!(level.getBlockEntity(pos) instanceof TinChestBlockEntity chest)) return;
        if (ItemStack.isSameItem(chest.label(), held)) return;
        if (!level.isClientSide()) {
            if (!Domain.mayUse(level, pos, player)) {
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
                return;
            }
            ItemStack old = chest.takeLabel();
            chest.setLabel(held.copyWithCount(1));
            if (!player.hasInfiniteMaterials()) held.shrink(1);
            if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old, net.minecraft.util.Prediction.SERVER_ONLY);
            player.sendOverlayMessage(Component.translatable("message.tingolems.label.set", chest.label().getItemName()));
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** Whether a click landed on the label frame: on the front face, inside the frame's rectangle. */
    public static boolean onFrame(BlockState state, BlockPos pos, BlockHitResult hit) {
        Direction facing = state.getValue(FACING);
        if (hit.getDirection() != facing) return false;
        Vec3 at = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        // How far along the face from its left edge, as the player sees it.
        Direction right = facing.getCounterClockWise();
        double across = right.getAxis() == Direction.Axis.X ? at.x : at.z;
        if (right.getAxisDirection() == Direction.AxisDirection.NEGATIVE) across = 1 - across;
        double shift = switch (state.getValue(TYPE)) {
            case SINGLE -> 0;
            // A pair shares one frame across the seam.
            case LEFT -> -0.5;
            case RIGHT -> 0.5;
        };
        double u = (across - shift) * 16, v = at.y * 16;
        return u >= FRAME_LEFT && u <= FRAME_RIGHT && v >= FRAME_BOTTOM && v <= FRAME_TOP;
    }

    @Override
    public boolean chestCanConnectTo(BlockState state) {
        return state.is(this);
    }

    /** A chest's storage, both halves of a pair together, whether or not something sits on its lid. */
    public static @Nullable Container storage(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof TinChestBlock block ? ChestBlock.getContainer(block, state, level, pos, true) : null;
    }

    /** The other half of a pair, or null for a single chest. */
    public static @Nullable BlockPos partner(BlockState state, BlockPos pos) {
        return state.getValue(TYPE) == ChestType.SINGLE ? null : ChestBlock.getConnectedBlockPos(pos, state);
    }
}
