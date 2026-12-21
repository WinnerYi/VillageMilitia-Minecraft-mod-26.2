package com.example.examplemod.ai.militia;

import com.example.examplemod.entity.VillageMilitiaEntity;
import java.util.EnumSet;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class MilitiaSmithingMaintenanceGoal extends Goal {
    private static final int SEARCH_RADIUS = 14;
    private static final int APPROACH_TIMEOUT = 100;
    private static final int WORK_DURATION = 48;
    private static final int REPAIR_PER_SESSION = 12;

    private final VillageMilitiaEntity mob;
    private int cooldownTicks = 180;
    private int approachTicks;
    private int workTicks;
    private boolean workingPhase;
    private BlockPos stationPos;

    public MilitiaSmithingMaintenanceGoal(VillageMilitiaEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
            return false;
        }
        if (this.mob.isBellRallied() || this.mob.isCelebrating() || this.mob.isEatingFood() || this.mob.isPassenger()) {
            return false;
        }
        VillageMilitiaEntity.MilitiaMode mode = this.mob.getMilitiaMode();
        if (mode == VillageMilitiaEntity.MilitiaMode.FOLLOW || mode == VillageMilitiaEntity.MilitiaMode.GUARD) {
            return false;
        }
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }

        boolean needsRepair = this.hasDamagedEquipment();
        if (!needsRepair && this.mob.getRandom().nextFloat() > 0.25F) {
            this.cooldownTicks = 180;
            return false;
        }

        BlockPos found = this.findSmithingStation();
        if (found == null) {
            this.cooldownTicks = 200;
            return false;
        }

        this.stationPos = found;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.stationPos == null) {
            return false;
        }
        if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
            return false;
        }
        if (this.mob.isBellRallied() || this.mob.isCelebrating() || this.mob.isEatingFood() || this.mob.isPassenger()) {
            return false;
        }
        if (!this.isValidStation(this.mob.level().getBlockState(this.stationPos))) {
            return false;
        }
        return this.workingPhase ? this.workTicks < WORK_DURATION : this.approachTicks < APPROACH_TIMEOUT;
    }

    @Override
    public void start() {
        this.approachTicks = 0;
        this.workTicks = 0;
        this.workingPhase = false;
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        this.stationPos = null;
        this.workingPhase = false;
        this.approachTicks = 0;
        this.workTicks = 0;
        this.cooldownTicks = ThreadLocalRandom.current().nextInt(320, 520);
    }

    @Override
    public void tick() {
        if (this.stationPos == null) {
            return;
        }

        double cx = this.stationPos.getX() + 0.5D;
        double cy = this.stationPos.getY() + 0.7D;
        double cz = this.stationPos.getZ() + 0.5D;
        this.mob.getLookControl().setLookAt(cx, cy, cz, 30.0F, 30.0F);

        if (!this.workingPhase) {
            this.approachTicks++;
            if (this.mob.distanceToSqr(cx, this.stationPos.getY(), cz) <= 5.2D) {
                this.mob.getNavigation().stop();
                this.workingPhase = true;
                this.workTicks = 0;
            } else if (this.approachTicks % 10 == 1 || this.mob.getNavigation().isDone()) {
                this.mob.getNavigation().moveTo(cx, this.stationPos.getY(), cz, 0.55D);
            }
            return;
        }

        this.workTicks++;
        if (this.workTicks % 14 == 4) {
            this.mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            BlockState state = this.mob.level().getBlockState(this.stationPos);
            if (state.is(Blocks.GRINDSTONE)) {
                this.mob.playSound(SoundEvents.GRINDSTONE_USE, 0.55F, 1.0F + this.mob.getRandom().nextFloat() * 0.2F);
            } else {
                this.mob.playSound(SoundEvents.ANVIL_USE, 0.4F, 1.2F + this.mob.getRandom().nextFloat() * 0.15F);
            }

            if (this.mob.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                    ParticleTypes.CRIT,
                    cx,
                    this.stationPos.getY() + 1.05D,
                    cz,
                    6,
                    0.22D,
                    0.15D,
                    0.22D,
                    0.06D
                );
            }
        }

        if (this.workTicks >= WORK_DURATION) {
            this.repairEquipment();
        }
    }

    private boolean hasDamagedEquipment() {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = this.mob.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem() && stack.getDamageValue() > 0) {
                return true;
            }
        }
        return false;
    }

    private void repairEquipment() {
        boolean repairedAny = false;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = this.mob.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem() && stack.getDamageValue() > 0) {
                stack.setDamageValue(Math.max(0, stack.getDamageValue() - REPAIR_PER_SESSION));
                repairedAny = true;
            }
        }
        if (this.mob.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.mob.getX(),
                this.mob.getEyeY() + 0.2D,
                this.mob.getZ(),
                repairedAny ? 6 : 3,
                0.3D,
                0.25D,
                0.3D,
                0.02D
            );
        }
    }

    private BlockPos findSmithingStation() {
        BlockPos origin = this.mob.blockPosition();
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (BlockPos pos : BlockPos.betweenClosed(
            origin.offset(-SEARCH_RADIUS, -2, -SEARCH_RADIUS),
            origin.offset(SEARCH_RADIUS, 2, SEARCH_RADIUS)
        )) {
            if (this.isValidStation(this.mob.level().getBlockState(pos))) {
                double d = pos.distSqr(origin);
                if (d < bestDistSq) {
                    bestDistSq = d;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }

    private boolean isValidStation(BlockState state) {
        return state.is(Blocks.GRINDSTONE)
            || state.is(Blocks.SMITHING_TABLE)
            || state.is(Blocks.ANVIL)
            || state.is(Blocks.CHIPPED_ANVIL)
            || state.is(Blocks.DAMAGED_ANVIL);
    }
}
