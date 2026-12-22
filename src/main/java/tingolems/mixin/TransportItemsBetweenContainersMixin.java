package tingolems.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tingolems.chest.TinChestBlock;
import tingolems.chest.TinChestBlockEntity;

/**
 * Lets copper golems deliver to tin chests. Vanilla names the two blocks a copper golem delivers to (chest and trapped
 * chest) in code, so a tag cannot add to them. A labeled tin chest takes only its own item from a copper golem, even
 * while empty; an unlabeled one follows the golem's usual rule (empty, or already holding the item).
 */
@Mixin(TransportItemsBetweenContainers.class)
abstract class TransportItemsBetweenContainersMixin {
    @Inject(method = "isWantedBlock", at = @At("RETURN"), cancellable = true)
    private void tingolems$deliverToTinChests(PathfinderMob mob, BlockState block, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValue() && !mob.getMainHandItem().isEmpty() && block.getBlock() instanceof TinChestBlock) result.setReturnValue(true);
    }

    @Inject(method = "matchesLeavingItemsRequirement", at = @At("HEAD"), cancellable = true)
    private static void tingolems$respectLabels(PathfinderMob body, Container container, CallbackInfoReturnable<Boolean> result) {
        TinChestBlockEntity chest = TinChestBlockEntity.of(container);
        if (chest == null) return;
        ItemStack label = chest.label();
        if (!label.isEmpty()) result.setReturnValue(ItemStack.isSameItem(label, body.getMainHandItem()));
    }
}
