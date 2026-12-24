package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

public class DruidFollowOwnerGoal extends Goal {
    private final VillageDruidEntity druid;
    private final double speedModifier;
    private final float startDistance;
    private final float stopDistance;
    private @Nullable Player owner;
    private int recalcTicks;

    public DruidFollowOwnerGoal(VillageDruidEntity druid, double speedModifier, float startDistance, float stopDistance) {
        this.druid = druid;
        this.speedModifier = speedModifier;
        this.startDistance = startDistance;
        this.stopDistance = stopDistance;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.druid.getDruidMode() != VillageDruidEntity.DruidMode.FOLLOW) {
            return false;
        }
        if (this.druid.isCasting() || this.druid.isBellRallied()) {
            return false;
        }
        if (this.druid.getTarget() != null && this.druid.getTarget().isAlive()) {
            return false;
        }
        Player ownerPlayer = this.druid.getOwner();
        if (ownerPlayer == null || !ownerPlayer.isAlive() || ownerPlayer.isSpectator()) {
            return false;
        }
        if (this.druid.distanceToSqr(ownerPlayer) < (double) (this.startDistance * this.startDistance)) {
            return false;
        }
        this.owner = ownerPlayer;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.druid.getDruidMode() != VillageDruidEntity.DruidMode.FOLLOW) {
            return false;
        }
        if (this.druid.isCasting() || this.druid.isBellRallied()) {
            return false;
        }
        if (this.druid.getTarget() != null && this.druid.getTarget().isAlive()) {
            return false;
        }
        if (this.owner == null || !this.owner.isAlive() || this.owner.isSpectator()) {
            return false;
        }
        return this.druid.distanceToSqr(this.owner) > (double) (this.stopDistance * this.stopDistance);
    }

    @Override
    public void start() {
        this.recalcTicks = 0;
    }

    @Override
    public void stop() {
        this.owner = null;
        this.druid.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (this.owner == null) {
            return;
        }
        this.druid.getLookControl().setLookAt(this.owner, 15.0F, 15.0F);
        if (--this.recalcTicks <= 0 || this.druid.getNavigation().isDone()) {
            this.recalcTicks = 10;
            this.druid.getNavigation().moveTo(this.owner, this.speedModifier);
        }
    }
}
