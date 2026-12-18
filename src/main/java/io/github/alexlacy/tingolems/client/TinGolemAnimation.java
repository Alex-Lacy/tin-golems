package io.github.alexlacy.tingolems.client;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import org.joml.Vector3f;

/** The tin golem's own moves. Everything else it does is the copper golem's animation, played a little faster. */
public final class TinGolemAnimation {
    private TinGolemAnimation() {}

    /** How far the head hangs forward while the golem is switched off, in degrees. */
    public static final float OFF_HEAD_DROOP = 22.0F;

    /** Switching on: a shudder, the head snaps up and spins once, a look left and right, arms shake out. */
    public static final AnimationDefinition WAKE = AnimationDefinition.Builder.withLength(1.5F)
            .addAnimation("head", rotation(
                    smooth(0.0F, OFF_HEAD_DROOP, 0, 0),
                    smooth(0.2F, OFF_HEAD_DROOP + 6, 0, 0),
                    smooth(0.4F, -14, 0, 0),
                    linear(0.5F, -8, 0, 0),
                    linear(0.9F, 0, 360, 0),
                    smooth(1.05F, 0, 385, 0),
                    smooth(1.25F, 0, 335, 0),
                    smooth(1.5F, 0, 360, 0)))
            .addAnimation("body", position(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.2F, 0, -0.6F, 0),
                    smooth(0.4F, 0, 1.2F, 0),
                    smooth(0.55F, 0, 0, 0),
                    smooth(1.5F, 0, 0, 0)))
            .addAnimation("right_arm", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.4F, -20, 0, 35),
                    smooth(0.6F, 10, 0, 12),
                    smooth(0.8F, -8, 0, 22),
                    smooth(1.1F, 0, 0, 0)))
            .addAnimation("left_arm", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.4F, -20, 0, -35),
                    smooth(0.6F, 10, 0, -12),
                    smooth(0.8F, -8, 0, -22),
                    smooth(1.1F, 0, 0, 0)))
            .build();

    /** Switching off: a last look up, then the head sinks and the arms settle. */
    public static final AnimationDefinition SLEEP = AnimationDefinition.Builder.withLength(1.5F)
            .addAnimation("head", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.3F, -12, 0, 0),
                    smooth(0.9F, OFF_HEAD_DROOP + 8, 0, 0),
                    smooth(1.15F, OFF_HEAD_DROOP - 4, 0, 0),
                    smooth(1.5F, OFF_HEAD_DROOP, 0, 0)))
            .addAnimation("body", position(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.3F, 0, 0.4F, 0),
                    smooth(0.9F, 0, -0.6F, 0),
                    smooth(1.5F, 0, 0, 0)))
            .addAnimation("right_arm", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.3F, -10, 0, 14),
                    smooth(0.9F, 6, 0, 0),
                    smooth(1.5F, 0, 0, 0)))
            .addAnimation("left_arm", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.3F, -10, 0, -14),
                    smooth(0.9F, 6, 0, 0),
                    smooth(1.5F, 0, 0, 0)))
            .build();

    /** A drop-off chest emptied: arms up, two little hops. */
    public static final AnimationDefinition PROUD = AnimationDefinition.Builder.withLength(1.2F)
            .addAnimation("head", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.2F, -18, 0, 0),
                    smooth(0.9F, -18, 0, 0),
                    smooth(1.2F, 0, 0, 0)))
            .addAnimation("body", position(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.1F, 0, -0.5F, 0),
                    smooth(0.28F, 0, 2.2F, 0),
                    smooth(0.46F, 0, 0, 0),
                    smooth(0.52F, 0, -0.4F, 0),
                    smooth(0.7F, 0, 1.8F, 0),
                    smooth(0.88F, 0, 0, 0),
                    smooth(1.2F, 0, 0, 0)))
            .addAnimation("right_leg", position(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.28F, 0, 2.2F, 0),
                    smooth(0.46F, 0, 0, 0),
                    smooth(0.7F, 0, 1.8F, 0),
                    smooth(0.88F, 0, 0, 0)))
            .addAnimation("left_leg", position(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.28F, 0, 2.2F, 0),
                    smooth(0.46F, 0, 0, 0),
                    smooth(0.7F, 0, 1.8F, 0),
                    smooth(0.88F, 0, 0, 0)))
            .addAnimation("right_arm", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.2F, -165, 0, 22),
                    smooth(0.45F, -150, 0, 30),
                    smooth(0.7F, -165, 0, 22),
                    smooth(0.9F, -150, 0, 30),
                    smooth(1.2F, 0, 0, 0)))
            .addAnimation("left_arm", rotation(
                    smooth(0.0F, 0, 0, 0),
                    smooth(0.2F, -165, 0, -22),
                    smooth(0.45F, -150, 0, -30),
                    smooth(0.7F, -165, 0, -22),
                    smooth(0.9F, -150, 0, -30),
                    smooth(1.2F, 0, 0, 0)))
            .build();

    private record Key(float time, float x, float y, float z, AnimationChannel.Interpolation interpolation) {}

    private static Key smooth(float time, float x, float y, float z) {
        return new Key(time, x, y, z, AnimationChannel.Interpolations.CATMULLROM);
    }

    private static Key linear(float time, float x, float y, float z) {
        return new Key(time, x, y, z, AnimationChannel.Interpolations.LINEAR);
    }

    private static AnimationChannel rotation(Key... keys) {
        return channel(AnimationChannel.Targets.ROTATION, true, keys);
    }

    private static AnimationChannel position(Key... keys) {
        return channel(AnimationChannel.Targets.POSITION, false, keys);
    }

    private static AnimationChannel channel(AnimationChannel.Target target, boolean degrees, Key... keys) {
        Keyframe[] frames = new Keyframe[keys.length];
        for (int i = 0; i < keys.length; i++) {
            Key key = keys[i];
            Vector3f value = degrees ? KeyframeAnimations.degreeVec(key.x, key.y, key.z) : KeyframeAnimations.posVec(key.x, key.y, key.z);
            frames[i] = new Keyframe(key.time, value, key.interpolation);
        }
        return new AnimationChannel(target, frames);
    }
}
