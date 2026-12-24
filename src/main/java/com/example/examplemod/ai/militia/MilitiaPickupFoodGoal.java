package com.example.examplemod.ai.militia;

import com.example.examplemod.entity.VillageMilitiaEntity;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;

public class MilitiaPickupFoodGoal extends Goal {
    private static final double SEARCH_RANGE = 8.0D;
    private static final double GUARD_MAX_RANGE_SQ = 5.0D * 5.0D;

    private final VillageMilitiaEntity mob;
    private final double moveSpeed;
    private @Nullable ItemEntity targetFood;
    private int scanCooldown;
    private int repathTicks;

    public MilitiaPickupFoodGoal(VillageMilitiaEntity mob, double moveSpeed) {
        this.mob = mob;
        this.moveSpeed = moveSpeed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private Mob getMover() {
        if (this.mob.isPassenger() && this.mob.getVehicle() instanceof Mob vehicle) {
            return vehicle;
        }
        return this.mob;
    }

    private boolean isSelfEligible() {
        if (!this.mob.isAlive()
            || (this.mob.getTarget() != null && this.mob.getTarget().isAlive())
            || this.mob.isBellRallied()
            || this.mob.isEatingFood()
            || this.mob.isCelebrating()) {
            return false;
        }
        var ration = this.mob.getRationStack();
        return ration.isEmpty() || ration.getCount() < ration.getMaxStackSize();
    }

    private boolean isValidFoodItem(@Nullable ItemEntity itemEntity) {
        if (itemEntity == null || !itemEntity.isAlive() || itemEntity.isRemoved()) {
            return false;
        }
        if (!this.mob.canAcceptFoodIntoRation(itemEntity.getItem())) {
            return false;
        }
        if (this.mob.getMilitiaMode() == VillageMilitiaEntity.MilitiaMode.GUARD) {
            double distFromGuardSq = itemEntity.blockPosition().distSqr(this.mob.getGuardPos());
            if (distFromGuardSq > GUARD_MAX_RANGE_SQ) {
                return false;
            }
        }
        return this.mob.distanceToSqr(itemEntity) <= SEARCH_RANGE * SEARCH_RANGE;
    }

    private @Nullable ItemEntity findNearestFood() {
        List<ItemEntity> items = this.mob.level().getEntitiesOfClass(
            ItemEntity.class,
            this.mob.getBoundingBox().inflate(SEARCH_RANGE, 3.0D, SEARCH_RANGE),
            this::isValidFoodItem
        );
        if (items.isEmpty()) {
            return null;
        }
        items.sort((a, b) -> Double.compare(this.mob.distanceToSqr(a), this.mob.distanceToSqr(b)));
        return items.get(0);
    }

    @Override
    public boolean canUse() {
        if (!this.isSelfEligible()) {
            return false;
        }
        if (this.scanCooldown > 0) {
            this.scanCooldown--;
            return false;
        }
        this.scanCooldown = 10;

        ItemEntity found = this.findNearestFood();
        if (found == null) {
            return false;
        }
        this.targetFood = found;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.isSelfEligible() && this.isValidFoodItem(this.targetFood);
    }

    @Override
    public void start() {
        this.repathTicks = 0;
    }

    @Override
    public void stop() {
        this.targetFood = null;
        this.getMover().getNavigation().stop();
    }

    @Override
    public void tick() {
        if (this.targetFood == null) {
            return;
        }
        this.mob.getLookControl().setLookAt(this.targetFood, 25.0F, 25.0F);
        if (this.repathTicks-- <= 0 || this.getMover().getNavigation().isDone()) {
            this.repathTicks = 8;
            Mob mover = this.getMover();
            double speed = mover != this.mob ? this.moveSpeed * 1.85D : this.moveSpeed;
            mover.getNavigation().moveTo(
                this.targetFood.getX(),
                this.targetFood.getY(),
                this.targetFood.getZ(),
                speed
            );
        }
    }
}
