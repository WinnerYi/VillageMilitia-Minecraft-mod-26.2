package com.example.examplemod.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;

public interface VillageUnit {
    void triggerBellRally(BlockPos bellPos, int durationTicks);

    @Nullable
    BlockPos getRallyPos();

    int getRallyTicks();

    void clearBellRally();

    default boolean isBellRallied() {
        return this.getRallyPos() != null && this.getRallyTicks() > 0;
    }

    void triggerCelebration(int durationTicks, boolean launchFirework);

    boolean isCelebrating();
}
