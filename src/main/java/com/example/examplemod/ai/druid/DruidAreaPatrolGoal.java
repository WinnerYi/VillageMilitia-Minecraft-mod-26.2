package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

public class DruidAreaPatrolGoal extends WaterAvoidingRandomStrollGoal {
    private final VillageDruidEntity druid;

    public DruidAreaPatrolGoal(VillageDruidEntity druid, double speed) {
        super(druid, speed);
        this.druid = druid;
    }

    @Override
    public boolean canUse() {
        if (this.druid.getDruidMode() != VillageDruidEntity.DruidMode.PATROL) {
            return false;
        }
        if (this.druid.isCasting() || this.druid.isBellRallied()) {
            return false;
        }
        return super.canUse();
    }

    @Override
    protected Vec3 getPosition() {
        BlockPos center = this.druid.getGuardPos();
        Vec3 centerVec = Vec3.atBottomCenterOf(center);
        return LandRandomPos.getPosTowards(this.druid, 12, 6, centerVec);
    }
}
