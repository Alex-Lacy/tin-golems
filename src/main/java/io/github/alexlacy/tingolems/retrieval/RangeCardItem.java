package io.github.alexlacy.tingolems.retrieval;

import io.github.alexlacy.tingolems.Config;
import io.github.alexlacy.tingolems.domain.Domain;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A range card. The one card in a retrieval block's card slot sets how far the block reaches. */
public class RangeCardItem extends Item {
    private final int tier;

    public RangeCardItem(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public int tier() {
        return tier;
    }

    /** The tier of the card in a stack, or 0 if it is not a card. */
    public static int tierOf(ItemStack stack) {
        return stack.getItem() instanceof RangeCardItem card ? card.tier : 0;
    }

    /** Range Card IV: reaches the owner's whole domain, home territory and outposts. Only with Dominion. */
    public static final int DOMAIN_TIER = 4;

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        if (tier == DOMAIN_TIER) {
            lines.accept(Component.translatable("item.tingolems.range_card.domain").withStyle(ChatFormatting.GRAY));
            lines.accept(Component.translatable("item.tingolems.range_card.domain_fuel").withStyle(ChatFormatting.GRAY));
            if (!Domain.present()) lines.accept(Component.translatable("item.tingolems.range_card.needs_dominion").withStyle(ChatFormatting.RED));
            return;
        }
        int range;
        try {
            range = Config.range(tier);
        } catch (IllegalStateException e) {
            return; // no world is loaded yet, so the config is not either
        }
        lines.accept(Component.translatable("item.tingolems.range_card.reach", range).withStyle(ChatFormatting.GRAY));
    }
}
