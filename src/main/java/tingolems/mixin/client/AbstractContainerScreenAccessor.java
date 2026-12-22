package tingolems.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla's chest screen fixes its own size, so the wider tin chest screen sets it afterwards. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Mutable
    @Accessor("imageWidth")
    void tingolems$setImageWidth(int width);

    @Mutable
    @Accessor("imageHeight")
    void tingolems$setImageHeight(int height);
}
