package io.github.alexlacy.tingolems.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.alexlacy.tingolems.golem.TinGolem;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.animation.definitions.CopperGolemAnimation;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.animal.golem.CopperGolemModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The copper golem's build with a tin golem's kit on it: a pack on the back for the extra stacks it carries and a
 * plate on each shoulder. The part names match the copper golem's, so its animations fit as they are.
 */
public class TinGolemModel extends EntityModel<TinGolemRenderState> implements ArmedModel<TinGolemRenderState> {
    /** A chest visit takes two seconds where the copper golem takes three. */
    private static final float INTERACTION_SPEED = 1.5F;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final KeyframeAnimation walk, walkWithItem, idle, getItem, getNoItem, dropItem, dropNoItem, wake, sleep, proud;

    public TinGolemModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        this.rightArm = body.getChild("right_arm");
        this.leftArm = body.getChild("left_arm");
        this.walk = CopperGolemAnimation.COPPER_GOLEM_WALK.bake(root);
        this.walkWithItem = CopperGolemAnimation.COPPER_GOLEM_WALK_ITEM.bake(root);
        this.idle = CopperGolemAnimation.COPPER_GOLEM_IDLE.bake(root);
        this.getItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_NOITEM_GET.bake(root);
        this.getNoItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_NOITEM_NOGET.bake(root);
        this.dropItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_ITEM_DROP.bake(root);
        this.dropNoItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_ITEM_NODROP.bake(root);
        this.wake = TinGolemAnimation.WAKE.bake(root);
        this.sleep = TinGolemAnimation.SLEEP.bake(root);
        this.proud = TinGolemAnimation.PROUD.bake(root);
    }

    public static LayerDefinition createBodyLayer() {
        return CopperGolemModel.createBodyLayer().apply(mesh -> {
            PartDefinition body = mesh.getRoot().getChild("body");
            body.addOrReplaceChild("pack", CubeListBuilder.create()
                    .texOffs(0, 40).addBox(-3.0F, -5.5F, 3.0F, 6.0F, 5.0F, 2.0F, CubeDeformation.NONE), PartPose.ZERO);
            body.getChild("right_arm").addOrReplaceChild("right_shoulder", CubeListBuilder.create()
                    .texOffs(18, 40).addBox(-3.5F, -1.5F, -2.5F, 4.0F, 3.0F, 5.0F, CubeDeformation.NONE), PartPose.ZERO);
            body.getChild("left_arm").addOrReplaceChild("left_shoulder", CubeListBuilder.create()
                    .texOffs(38, 40).addBox(-0.5F, -1.5F, -2.5F, 4.0F, 3.0F, 5.0F, CubeDeformation.NONE), PartPose.ZERO);
            return mesh;
        });
    }

    @Override
    public void setupAnim(TinGolemRenderState state) {
        super.setupAnim(state);
        if (state.mode == TinGolem.Mode.OFF) {
            head.xRot = TinGolemAnimation.OFF_HEAD_DROOP * (float) (Math.PI / 180.0);
            return;
        }
        if (!state.mode.still()) {
            head.xRot = state.xRot * (float) (Math.PI / 180.0);
            head.yRot = state.yRot * (float) (Math.PI / 180.0);
            if (state.rightHandItemState.isEmpty() && state.leftHandItemState.isEmpty()) {
                walk.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 2.0F, 2.5F);
            } else {
                walkWithItem.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 2.0F, 2.5F);
                holdItem();
            }
        }
        idle.apply(state.idle, state.ageInTicks);
        getItem.apply(state.getItem, state.ageInTicks, INTERACTION_SPEED);
        getNoItem.apply(state.getNoItem, state.ageInTicks, INTERACTION_SPEED);
        dropItem.apply(state.dropItem, state.ageInTicks, INTERACTION_SPEED);
        dropNoItem.apply(state.dropNoItem, state.ageInTicks, INTERACTION_SPEED);
        wake.apply(state.wake, state.ageInTicks);
        sleep.apply(state.sleep, state.ageInTicks);
        proud.apply(state.proud, state.ageInTicks);
    }

    /** Arms out in front while something is carried, as the copper golem holds them. */
    private void holdItem() {
        rightArm.xRot = Math.min(rightArm.xRot, -0.87266463F);
        leftArm.xRot = Math.min(leftArm.xRot, -0.87266463F);
        rightArm.yRot = Math.min(rightArm.yRot, -0.1134464F);
        leftArm.yRot = Math.max(leftArm.yRot, 0.1134464F);
        rightArm.zRot = Math.min(rightArm.zRot, -0.064577185F);
        leftArm.zRot = Math.max(leftArm.zRot, 0.064577185F);
    }

    @Override
    public void translateToHand(TinGolemRenderState state, HumanoidArm arm, PoseStack poseStack) {
        root.translateAndRotate(poseStack);
        body.translateAndRotate(poseStack);
        (arm == HumanoidArm.RIGHT ? rightArm : leftArm).translateAndRotate(poseStack);
        boolean atChest = switch (state.mode) {
            case GETTING_ITEM, GETTING_NO_ITEM, DROPPING_ITEM, DROPPING_NO_ITEM -> true;
            default -> false;
        };
        if (atChest) {
            poseStack.scale(0.55F, 0.55F, 0.55F);
            poseStack.translate(-0.125F, 0.3125F, -0.1875F);
        } else {
            poseStack.rotateDegrees(Axis.YP, arm == HumanoidArm.RIGHT ? -90.0F : 90.0F);
            poseStack.translate(0.0F, 0.0F, 0.125F);
        }
    }
}
