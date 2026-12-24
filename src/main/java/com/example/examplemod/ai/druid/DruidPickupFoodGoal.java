package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;

public class DruidPickupFoodGoal extends Goal {
    private static final double SEARCH_RANGE = 8.0D;
    private static final double GUARD_MAX_RANGE_SQ = 5.0D * 5.0D;

    private final VillageDruidEntity druid;
    private final double moveSpeed;
    private @Nullable ItemEntity targetFood;
    private int scanCooldown;
    private int repathTicks;

    public DruidPickupFoodGoal(VillageDruidEntity druid, double moveSpeed) {
        this.druid = druid;
        this.moveSpeed = moveSpeed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private boolean isSelfEligible() {
        if (!this.druid.isAlive()
            || (this.druid.getTarget() != null && this.druid.getTarget().isAlive())
            || this.druid.isBellRallied()
            || this.druid.isCasting()
            || this.druid.isEatingFood()
            || this.druid.isCelebrating()) {
            return false;
        }
        return this.druid.hasSpaceForFood();
    }

    private boolean isValidFoodItem(@Nullable ItemEntity itemEntity) {
        if (itemEntity == null || !itemEntity.isAlive() || itemEntity.isRemoved()) {
            return false;
        }
        if (!this.druid.canAcceptFood(itemEntity.getItem())) {
            return false;
        }
        if (this.druid.getDruidMode() == VillageDruidEntity.DruidMode.GUARD) {
            double distFromGuardSq = itemEntity.blockPosition().distSqr(this.druid.getGuardPos());
            if (distFromGuardSq > GUARD_MAX_RANGE_SQ) {
                return false;
            }
        }
        return this.druid.distanceToSqr(itemEntity) <= SEARCH_RANGE * SEARCH_RANGE;
    }

    private @Nullable ItemEntity findNearestFood() {
        List<ItemEntity> items = this.druid.level().getEntitiesOfClass(
            ItemEntity.class,
            this.druid.getBoundingBox().inflate(SEARCH_RANGE, 3.0D, SEARCH_RANGE),
            this::isValidFoodItem
        );
        if (items.isEmpty()) {
            return null;
        }
        items.sort((a, b) -> Double.compare(this.druid.distanceToSqr(a), this.druid.distanceToSqr(b)));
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
        this.druid.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (this.targetFood == null) {
            return;
        }
        this.druid.getLookControl().setLookAt(this.targetFood, 25.0F, 25.0F);
        if (this.repathTicks-- <= 0 || this.druid.getNavigation().isDone()) {
            this.repathTicks = 8;
            this.druid.getNavigation().moveTo(
                this.targetFood.getX(),
                this.targetFood.getY(),
                this.targetFood.getZ(),
                this.moveSpeed
            );
        }
    }
}
