package io.github.alexlacy.tingolems.client;

import io.github.alexlacy.tingolems.golem.TinGolem;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.AnimationState;

public class TinGolemRenderState extends ArmedEntityRenderState {
    public TinGolem.Mode mode = TinGolem.Mode.OFF;
    /** How brightly the eyes and the lamp on the pack glow: 0 switched off, 1 fully on. */
    public float glow;
    public final AnimationState idle = new AnimationState();
    public final AnimationState getItem = new AnimationState();
    public final AnimationState getNoItem = new AnimationState();
    public final AnimationState dropItem = new AnimationState();
    public final AnimationState dropNoItem = new AnimationState();
    public final AnimationState wake = new AnimationState();
    public final AnimationState sleep = new AnimationState();
    public final AnimationState proud = new AnimationState();
}
