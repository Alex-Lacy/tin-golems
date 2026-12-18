package io.github.alexlacy.tingolems;

import net.neoforged.neoforge.common.ModConfigSpec;

/** The numbers worth tuning without a rebuild. Server-side; synced to clients. */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue GOLEM_RADIUS = B
            .comment("How far from its home dock a tin golem works, in blocks to each side. The copper golem searches 32 around itself.")
            .defineInRange("golemHorizontalRadius", 48, 8, 128);
    public static final ModConfigSpec.IntValue GOLEM_HEIGHT = B
            .comment("How far above and below its home dock a tin golem works, in blocks. The copper golem searches 8.")
            .defineInRange("golemVerticalRadius", 16, 2, 64);
    public static final ModConfigSpec.IntValue GOLEM_STACKS = B
            .comment("How many stacks a tin golem carries on one trip (1 to 4). The copper golem carries 16 items.")
            .defineInRange("golemCarriedStacks", 4, 1, 4);
    public static final ModConfigSpec.IntValue GOLEM_CHEST_TICKS = B
            .comment("Ticks a tin golem spends at a chest. The copper golem takes 60.")
            .defineInRange("golemChestTicks", 40, 10, 200);

    public static final ModConfigSpec.IntValue COAL_MINUTES = B
            .comment("Minutes a retrieval block runs on one coal. A coal block lasts ten times as long.")
            .defineInRange("retrievalMinutesPerCoal", 60, 1, 6000);
    public static final ModConfigSpec.IntValue RANGE_BASE = B
            .comment("Retrieval block reach with no card, in blocks to each side.")
            .defineInRange("retrievalRangeBase", 16, 1, 256);
    public static final ModConfigSpec.IntValue RANGE_TIER_1 = B.defineInRange("retrievalRangeTier1", 32, 1, 256);
    public static final ModConfigSpec.IntValue RANGE_TIER_2 = B.defineInRange("retrievalRangeTier2", 48, 1, 256);
    public static final ModConfigSpec.IntValue RANGE_TIER_3 = B.defineInRange("retrievalRangeTier3", 64, 1, 256);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}

    /** Reach for a card tier; tier 0 is no card. */
    public static int range(int tier) {
        return switch (tier) {
            case 1 -> RANGE_TIER_1.get();
            case 2 -> RANGE_TIER_2.get();
            case 3 -> RANGE_TIER_3.get();
            default -> RANGE_BASE.get();
        };
    }
}
