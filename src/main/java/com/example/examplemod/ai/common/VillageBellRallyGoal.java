package com.example.examplemod.ai.common;

import com.example.examplemod.entity.VillageMilitiaEntity;
import com.example.examplemod.entity.VillageUnit;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public class VillageBellRallyGoal<T extends PathfinderMob & VillageUnit> extends Goal {
    private final T unit;
    private final double moveSpeed;
    private Vec3 standPoint;
    private int repathTicks;

    public VillageBellRallyGoal(T unit, double moveSpeed) {
        this.unit = unit;
        this.moveSpeed = moveSpeed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private Mob getMover() {
        if (this.unit.isPassenger() && this.unit.getVehicle() instanceof Mob vehicle) {
            return vehicle;
        }
        return this.unit;
    }

    @Override
    public boolean canUse() {
        if (!this.unit.isBellRallied()) {
            return false;
        }
        // Combat always takes priority over moving to the bell
        return this.unit.getTarget() == null || !this.unit.getTarget().isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return this.unit.isBellRallied()
            && (this.unit.getTarget() == null || !this.unit.getTarget().isAlive());
    }

    @Override
    public void start() {
        BlockPos bellPos = this.unit.getRallyPos();
        if (bellPos != null) {
            // Spread units in a defensive ring (2.5 - 4.5 blocks around the bell)
            double angle = (this.unit.getId() * 1.6180339887D) * Math.PI * 2.0D;
            double radius = 2.5D + (this.unit.getRandom().nextDouble() * 2.0D);
            this.standPoint = new Vec3(
                bellPos.getX() + 0.5D + Math.cos(angle) * radius,
                bellPos.getY(),
                bellPos.getZ() + 0.5D + Math.sin(angle) * radius
            );
        } else {
            this.standPoint = null;
        }
        this.repathTicks = 0;
    }

    @Override
    public void stop() {
        this.getMover().getNavigation().stop();
        if (this.unit instanceof VillageMilitiaEntity militia
            && militia.isUsingItem()
            && militia.getUsedItemHand() == InteractionHand.OFF_HAND) {
            militia.stopUsingItem();
        }
        this.standPoint = null;
    }

    @Override
    public void tick() {
        BlockPos bellPos = this.unit.getRallyPos();
        if (bellPos == null) {
            return;
        }

        Vec3 destination = this.standPoint != null
            ? this.standPoint
            : Vec3.atBottomCenterOf(bellPos);

        Mob mover = this.getMover();
        double distSq = mover.distanceToSqr(destination);

        if (distSq > 4.0D) {
            if (this.repathTicks-- <= 0 || mover.getNavigation().isDone()) {
                this.repathTicks = 12;
                double speed = mover != this.unit ? this.moveSpeed * 1.9D : this.moveSpeed;
                mover.getNavigation().moveTo(destination.x, destination.y, destination.z, speed);
            }
            this.unit.getLookControl().setLookAt(destination.x, destination.y + 1.0D, destination.z, 30.0F, 30.0F);
        } else {
            mover.getNavigation().stop();
            // Stand guard scanning outward from the bell
            double outX = this.unit.getX() + (this.unit.getX() - (bellPos.getX() + 0.5D)) * 2.0D;
            double outZ = this.unit.getZ() + (this.unit.getZ() - (bellPos.getZ() + 0.5D)) * 2.0D;
            this.unit.getLookControl().setLookAt(outX, this.unit.getEyeY(), outZ, 20.0F, 20.0F);

            if (this.unit instanceof VillageMilitiaEntity militia
                && !militia.isShieldDisabled()
                && !militia.isUsingItem()
                && militia.getOffhandItem().is(Items.SHIELD)) {
                militia.startUsingItem(InteractionHand.OFF_HAND);
            }
        }
    }
}
