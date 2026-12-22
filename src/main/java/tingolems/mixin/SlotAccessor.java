package tingolems.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the tin chest menu move the slots that vanilla's chest menu has already laid out nine to a row. */
@Mixin(Slot.class)
public interface SlotAccessor {
    @Mutable
    @Accessor("x")
    void tingolems$setX(int x);

    @Mutable
    @Accessor("y")
    void tingolems$setY(int y);
}
