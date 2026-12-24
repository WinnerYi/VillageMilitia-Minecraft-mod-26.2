package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

public class DruidReturnToGuardGoal extends Goal {
    private final VillageDruidEntity druid;
    private final double speed;

    public DruidReturnToGuardGoal(VillageDruidEntity druid, double speed) {
        this.druid = druid;
        this.speed = speed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (this.druid.getDruidMode() != VillageDruidEntity.DruidMode.GUARD) {
            return false;
        }
        if (this.druid.isCasting() || this.druid.isBellRallied()) {
            return false;
        }
        if (this.druid.getTarget() != null && this.druid.getTarget().isAlive()) {
            return false;
        }
        return !this.druid.getGuardPos().closerThan(this.druid.blockPosition(), 2.0D);
    }

    @Override
    public void start() {
        BlockPos pos = this.druid.getGuardPos();
        this.druid.getNavigation().moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, this.speed);
    }

    @Override
    public boolean canContinueToUse() {
        if (this.druid.getDruidMode() != VillageDruidEntity.DruidMode.GUARD) {
            return false;
        }
        if (this.druid.isCasting() || this.druid.isBellRallied()) {
            return false;
        }
        return !this.druid.getNavigation().isDone()
            && !this.druid.getGuardPos().closerThan(this.druid.blockPosition(), 1.5D)
            && (this.druid.getTarget() == null || !this.druid.getTarget().isAlive());
    }

    @Override
    public void stop() {
        this.druid.getNavigation().stop();
    }
}
