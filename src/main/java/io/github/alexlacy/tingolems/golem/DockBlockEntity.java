package io.github.alexlacy.tingolems.golem;

import io.github.alexlacy.tingolems.Content;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A home dock remembers which golem it belongs to. */
public class DockBlockEntity extends BlockEntity {
    private @Nullable UUID golem;

    public DockBlockEntity(BlockPos pos, BlockState state) {
        super(Content.DOCK_BE.get(), pos, state);
    }

    public @Nullable UUID golem() {
        return golem;
    }

    public void setGolem(UUID golem) {
        this.golem = golem;
        setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // If the golem died while this chunk was away, the dock goes too, on its next tick.
        if (level instanceof ServerLevel server) server.scheduleTick(worldPosition, getBlockState().getBlock(), 2);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        golem = input.read("golem", UUIDUtil.CODEC).orElse(null);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (golem != null) output.store("golem", UUIDUtil.CODEC, golem);
    }
}
