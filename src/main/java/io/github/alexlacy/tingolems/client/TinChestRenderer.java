package io.github.alexlacy.tingolems.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.alexlacy.tingolems.TinGolems;
import io.github.alexlacy.tingolems.chest.TinChestBlock;
import io.github.alexlacy.tingolems.chest.TinChestBlockEntity;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiblockChestResources;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws a tin chest: the vanilla chest shape in tin, plus the label frame on the front with the label item sitting in
 * it. A pair of chests shares one frame across the seam; each half draws its own half of the frame and the left half
 * draws the item.
 */
public class TinChestRenderer extends ChestRenderer<TinChestBlockEntity> {
    public static final MultiblockChestResources<ModelLayerLocation> FRAME_LAYERS = new MultiblockChestResources<>(
            new ModelLayerLocation(TinGolems.id("tin_chest_frame"), "main"),
            new ModelLayerLocation(TinGolems.id("tin_chest_frame_left"), "main"),
            new ModelLayerLocation(TinGolems.id("tin_chest_frame_right"), "main"));
    private static final MultiblockChestResources<SpriteId> TIN = sprites("tin");
    private static final MultiblockChestResources<SpriteId> WIRELESS = sprites("wireless_tin");
    /** The item sits inside the frame's rim, squashed nearly flat so that blocks do not stick out of it. */
    private static final float ITEM_SIZE = 6.5F / 16, ITEM_DEPTH = 0.3F, ITEM_Y = 5.0F / 16, ITEM_Z = 15.8F / 16;

    private final SpriteGetter sprites;
    private final MultiblockChestResources<Model.Simple> frames;
    private final ItemModelResolver itemModelResolver;

    public TinChestRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
        this.sprites = context.sprites();
        this.frames = FRAME_LAYERS.map(layer -> new Model.Simple(context.bakeLayer(layer), RenderTypes::entityCutoutCull));
        this.itemModelResolver = context.itemModelResolver();
    }

    private static MultiblockChestResources<SpriteId> sprites(String name) {
        return new MultiblockChestResources<>(TinGolems.id(name), TinGolems.id(name + "_left"), TinGolems.id(name + "_right")).map(Sheets.CHEST_MAPPER::apply);
    }

    /** The frame is a rim one pixel proud of the chest front, eight pixels square. */
    public static LayerDefinition frameLayer(ChestType type) {
        MeshDefinition mesh = new MeshDefinition();
        CubeListBuilder cubes = CubeListBuilder.create();
        float bottom = TinChestBlock.FRAME_BOTTOM, top = TinChestBlock.FRAME_TOP;
        switch (type) {
            case SINGLE -> cubes
                    .texOffs(0, 44).addBox(4, top - 1, 15, 8, 1, 1)
                    .texOffs(0, 47).addBox(4, bottom, 15, 8, 1, 1)
                    .texOffs(0, 50).addBox(4, bottom + 1, 15, 1, 6, 1)
                    .texOffs(6, 50).addBox(11, bottom + 1, 15, 1, 6, 1);
            case LEFT -> cubes
                    .texOffs(0, 44).addBox(0, top - 1, 15, 4, 1, 1)
                    .texOffs(0, 47).addBox(0, bottom, 15, 4, 1, 1)
                    .texOffs(0, 50).addBox(3, bottom + 1, 15, 1, 6, 1);
            case RIGHT -> cubes
                    .texOffs(0, 44).addBox(12, top - 1, 15, 4, 1, 1)
                    .texOffs(0, 47).addBox(12, bottom, 15, 4, 1, 1)
                    .texOffs(0, 50).addBox(12, bottom + 1, 15, 1, 6, 1);
        }
        mesh.getRoot().addOrReplaceChild("frame", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static class State extends ChestRenderState {
        public final ItemStackRenderState label = new ItemStackRenderState();
        public boolean hasLabel;
    }

    @Override
    public ChestRenderState createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TinChestBlockEntity chest, ChestRenderState state, float partialTicks, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        super.extractRenderState(chest, state, partialTicks, cameraPosition, breakProgress);
        State tin = (State) state;
        ItemStack label = chest.getLevel() == null || state.type == ChestType.RIGHT ? ItemStack.EMPTY : chest.label();
        tin.hasLabel = !label.isEmpty();
        if (tin.hasLabel) {
            itemModelResolver.updateForTopItem(tin.label, label, ItemDisplayContext.GUI, chest.getLevel(), null, (int) chest.getBlockPos().asLong());
        } else {
            tin.label.clear();
        }
    }

    @Override
    protected @Nullable SpriteId getCustomSprite(TinChestBlockEntity chest, ChestRenderState state) {
        boolean wireless = chest.getBlockState().getBlock() instanceof TinChestBlock block && block.wireless();
        return (wireless ? WIRELESS : TIN).select(state.type);
    }

    @Override
    public void submit(ChestRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        State tin = (State) state;
        poseStack.pushPose();
        poseStack.mulPose(modelTransformation(state.facing));
        if (state.customSprite != null) {
            Model.Simple frame = frames.select(state.type);
            collector.submitModel(frame, Unit.INSTANCE, poseStack, state.lightCoords, OverlayTexture.NO_OVERLAY, -1, state.customSprite, sprites, 0);
        }
        if (tin.hasLabel) {
            // For a pair, the frame is centred on the seam, which is this (left) half's edge.
            poseStack.translate(state.type == ChestType.SINGLE ? 0.5F : 0.0F, ITEM_Y, ITEM_Z);
            poseStack.scale(ITEM_SIZE, ITEM_SIZE, ITEM_SIZE * ITEM_DEPTH);
            tin.label.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        }
        poseStack.popPose();
    }
}
