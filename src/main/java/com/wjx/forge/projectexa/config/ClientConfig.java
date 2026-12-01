package com.wjx.forge.projectexa.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ClientConfig {
    public enum Position { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec.EnumValue<Position> EMC_DISPLAY_POSITION = BUILDER
            .comment("Screen corner used as the anchor for the EMC display.")
            .defineEnum("emcDisplayPosition", Position.TOP_LEFT);
    public static final ForgeConfigSpec.IntValue EMC_DISPLAY_OFFSET_X = BUILDER
            .comment("Horizontal offset from the chosen corner, in GUI pixels (positive moves right).")
            .defineInRange("emcDisplayOffsetX", 2, -10000, 10000);
    public static final ForgeConfigSpec.IntValue EMC_DISPLAY_OFFSET_Y = BUILDER
            .comment("Vertical offset from the chosen corner, in GUI pixels (positive moves down).")
            .defineInRange("emcDisplayOffsetY", 2, -10000, 10000);
    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private ClientConfig() { }
}
