package com.example.examplemod.ai.militia;
import java.util.EnumSet;
import com.example.examplemod.entity.VillageMilitiaEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.*;

import net.minecraft.core.BlockPos;


public class MilitiaReturnToGuardGoal extends Goal {
    private final VillageMilitiaEntity mob;
    private final double speed;

    public MilitiaReturnToGuardGoal(VillageMilitiaEntity mob, double speed) {
        this.mob = mob;
        this.speed = speed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private Mob getMovingEntity() {
        if (this.mob.isPassenger() && this.mob.getVehicle() instanceof Mob vehicle) {
            return vehicle;
        }
        return this.mob;
    }

    @Override
    public boolean canUse() {
        // 只有在 GUARD 模式、沒有敵對目標且遠離守衛點 2 格以上時啟用
        if (this.mob.getMilitiaMode() != VillageMilitiaEntity.MilitiaMode.GUARD) return false;
        if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) return false;
        
        BlockPos guardPos = this.mob.getGuardPos();
        return !guardPos.closerThan(this.mob.blockPosition(), 2.0D);
    }

    @Override
    public void start() {
        BlockPos pos = this.mob.getGuardPos();
        Mob mover = this.getMovingEntity();
        double moveSpeed = mover != this.mob ? this.speed * 2.0D : this.speed;
        mover.getNavigation().moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, moveSpeed);
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.getMilitiaMode() != VillageMilitiaEntity.MilitiaMode.GUARD) return false;
        BlockPos guardPos = this.mob.getGuardPos();
        return !this.getMovingEntity().getNavigation().isDone()
            && !guardPos.closerThan(this.mob.blockPosition(), 1.5D)
            && (this.mob.getTarget() == null || !this.mob.getTarget().isAlive());
    }

    @Override
    public void stop() {
        this.getMovingEntity().getNavigation().stop();
    }
}
