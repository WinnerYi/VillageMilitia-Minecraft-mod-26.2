package com.example.examplemod.ai.common;

import com.example.examplemod.entity.VillageMilitiaEntity;
import com.example.examplemod.entity.VillageUnit;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class VillageBellRallyGoal<T extends PathfinderMob & VillageUnit> extends Goal {
    private final T unit;
    private final double moveSpeed;
    private @Nullable Vec3 standPoint;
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

    public static boolean hasHeadroom(Level level, BlockPos feetPos, int requiredHeight) {
        BlockPos groundPos = feetPos.below();
        BlockState groundState = level.getBlockState(groundPos);
        if (groundState.getCollisionShape(level, groundPos).isEmpty() || !level.getFluidState(groundPos).isEmpty()) {
            return false;
        }
        for (int dy = 0; dy < requiredHeight; dy++) {
            BlockPos check = feetPos.above(dy);
            if (!level.getBlockState(check).getCollisionShape(level, check).isEmpty()
                || !level.getFluidState(check).isEmpty()) {
                return false;
            }
        }
        // For mounted riders (height 3), also ensure the 4 cardinal neighbors at head height (y+2) are clear
        // so the horse doesn't clip the rider's head into a 2-block overhang edge.
        if (requiredHeight >= 3) {
            BlockPos headPos = feetPos.above(2);
            for (BlockPos adj : new BlockPos[] { headPos.north(), headPos.south(), headPos.east(), headPos.west() }) {
                if (!level.getBlockState(adj).getCollisionShape(level, adj).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private @Nullable Vec3 findSafeRallyPoint(BlockPos bellPos, boolean mounted) {
        Level level = this.unit.level();
        int requiredHeight = mounted ? 3 : 2;
        double baseAngle = (this.unit.getId() * 1.6180339887D) * Math.PI * 2.0D;
        double[] radii = mounted
            ? new double[] { 4.5D, 5.5D, 6.5D, 7.5D, 3.5D }
            : new double[] { 3.0D, 4.0D, 2.5D, 5.0D };

        for (double radius : radii) {
            for (int step = 0; step < 8; step++) {
                double angle = baseAngle + step * (Math.PI / 4.0D);
                int targetX = (int) Math.floor(bellPos.getX() + 0.5D + Math.cos(angle) * radius);
                int targetZ = (int) Math.floor(bellPos.getZ() + 0.5D + Math.sin(angle) * radius);

                for (int dy = 2; dy >= -3; dy--) {
                    BlockPos candidate = new BlockPos(targetX, bellPos.getY() + dy, targetZ);
                    if (hasHeadroom(level, candidate, requiredHeight)) {
                        return Vec3.atBottomCenterOf(candidate);
                    }
                }
            }
        }
        return null;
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
            boolean mounted = this.unit.isPassenger();
            this.standPoint = this.findSafeRallyPoint(bellPos, mounted);
            if (this.standPoint == null && !mounted) {
                double angle = (this.unit.getId() * 1.6180339887D) * Math.PI * 2.0D;
                double radius = 2.5D + (this.unit.getRandom().nextDouble() * 2.0D);
                this.standPoint = new Vec3(
                    bellPos.getX() + 0.5D + Math.cos(angle) * radius,
                    bellPos.getY(),
                    bellPos.getZ() + 0.5D + Math.sin(angle) * radius
                );
            }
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

        Mob mover = this.getMover();
        boolean mounted = mover != this.unit;

        if (this.standPoint == null) {
            // Mounted unit found no safe clear spot near bell — hold outer guard cleanly
            mover.getNavigation().stop();
            this.standGuardOutward(bellPos);
            return;
        }

        double distSq = mover.distanceToSqr(this.standPoint);

        // Mounted safety check: if heading under a 2-block overhang near the bell, stop in the open instead!
        if (mounted && distSq > 4.0D) {
            Vec3 toDest = this.standPoint.subtract(mover.position());
            Vec3 horiz = new Vec3(toDest.x, 0.0D, toDest.z);
            if (horiz.lengthSqr() > 0.01D) {
                Vec3 stepAhead = mover.position().add(horiz.normalize().scale(1.2D));
                BlockPos aheadPos = BlockPos.containing(stepAhead.x, mover.getY(), stepAhead.z);
                if (!hasHeadroom(this.unit.level(), aheadPos, 3)) {
                    if (mover.distanceToSqr(Vec3.atCenterOf(bellPos)) <= 64.0D) {
                        mover.getNavigation().stop();
                        this.standPoint = mover.position();
                        this.standGuardOutward(bellPos);
                        return;
                    }
                }
            }
        }

        if (distSq > 4.0D) {
            if (this.repathTicks-- <= 0 || mover.getNavigation().isDone()) {
                this.repathTicks = 12;
                double speed = mounted ? this.moveSpeed * 1.9D : this.moveSpeed;
                mover.getNavigation().moveTo(this.standPoint.x, this.standPoint.y, this.standPoint.z, speed);
            }
            this.unit.getLookControl().setLookAt(
                this.standPoint.x,
                this.standPoint.y + 1.0D,
                this.standPoint.z,
                30.0F,
                30.0F
            );
        } else {
            mover.getNavigation().stop();
            this.standGuardOutward(bellPos);
        }
    }

    private void standGuardOutward(BlockPos bellPos) {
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
