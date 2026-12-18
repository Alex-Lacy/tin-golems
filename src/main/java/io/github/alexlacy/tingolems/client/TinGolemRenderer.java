package io.github.alexlacy.tingolems.client;

import io.github.alexlacy.tingolems.TinGolems;
import io.github.alexlacy.tingolems.golem.TinGolem;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class TinGolemRenderer extends MobRenderer<TinGolem, TinGolemRenderState, TinGolemModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(TinGolems.id("tin_golem"), "main");
    private static final Identifier TEXTURE = TinGolems.id("textures/entity/tin_golem/tin_golem.png");
    private static final Identifier GLOW = TinGolems.id("textures/entity/tin_golem/tin_golem_glow.png");

    public TinGolemRenderer(EntityRendererProvider.Context context) {
        super(context, new TinGolemModel(context.bakeLayer(LAYER)), 0.5F);
        addLayer(new LivingEntityEmissiveLayer<>(this, state -> GLOW, (state, age) -> state.glow, new TinGolemModel(context.bakeLayer(LAYER)),
                RenderTypes::entityTranslucentEmissive, false));
        addLayer(new ItemInHandLayer<>(this));
    }

    @Override
    public Identifier getTextureLocation(TinGolemRenderState state) {
        return TEXTURE;
    }

    @Override
    public TinGolemRenderState createRenderState() {
        return new TinGolemRenderState();
    }

    @Override
    public void extractRenderState(TinGolem golem, TinGolemRenderState state, float partialTicks) {
        super.extractRenderState(golem, state, partialTicks);
        ArmedEntityRenderState.extractArmedEntityRenderState(golem, state, itemModelResolver, partialTicks);
        state.mode = golem.mode();
        state.idle.copyFrom(golem.idleAnimation);
        state.getItem.copyFrom(golem.getItemAnimation);
        state.getNoItem.copyFrom(golem.getNoItemAnimation);
        state.dropItem.copyFrom(golem.dropItemAnimation);
        state.dropNoItem.copyFrom(golem.dropNoItemAnimation);
        state.wake.copyFrom(golem.wakeAnimation);
        state.sleep.copyFrom(golem.sleepAnimation);
        state.proud.copyFrom(golem.proudAnimation);
        state.glow = switch (state.mode) {
            case OFF -> 0.0F;
            case WAKING -> wakeGlow(golem.wakeAnimation.getTimeInMillis(state.ageInTicks) / 1000.0F);
            case POWERING_DOWN -> Mth.clamp(1.0F - golem.sleepAnimation.getTimeInMillis(state.ageInTicks) / 1100.0F, 0.0F, 1.0F);
            default -> 1.0F;
        };
    }

    /** The eyes flicker twice as the golem starts up, then come on and stay on. */
    private static float wakeGlow(float seconds) {
        if (seconds < 0.1F) return 0.0F;
        if (seconds < 0.18F) return 0.8F;
        if (seconds < 0.3F) return 0.1F;
        if (seconds < 0.36F) return 0.9F;
        if (seconds < 0.45F) return 0.3F;
        return Mth.clamp(0.3F + (seconds - 0.45F) * 3.0F, 0.0F, 1.0F);
    }
}
