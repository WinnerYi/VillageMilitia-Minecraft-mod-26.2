package com.example.examplemod.ai.common;

import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.entity.VillageMilitiaEntity;
import com.example.examplemod.entity.VillageUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class VillageGatherRestGoal<T extends PathfinderMob & VillageUnit> extends Goal {
    private static final int SEARCH_RADIUS = 16;
    private static final int APPROACH_TIMEOUT = 100;

    private final T unit;
    private final double moveSpeed;
    private int cooldownTicks = 100;
    private int approachTicks;
    private int restTicks;
    private int maxRestTicks;
    private boolean restingPhase;
    private BlockPos gatherPos;
    private Vec3 standSpot;
    private LivingEntity socialPartner;

    public VillageGatherRestGoal(T unit, double moveSpeed) {
        this.unit = unit;
        this.moveSpeed = moveSpeed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.unit.getTarget() != null && this.unit.getTarget().isAlive()) {
            return false;
        }
        if (this.unit.isBellRallied() || this.unit.isCelebrating() || this.unit.isPassenger()) {
            return false;
        }
        if (this.unit instanceof VillageMilitiaEntity militia) {
            if (militia.isEatingFood()) {
                return false;
            }
            VillageMilitiaEntity.MilitiaMode mode = militia.getMilitiaMode();
            if (mode == VillageMilitiaEntity.MilitiaMode.FOLLOW || mode == VillageMilitiaEntity.MilitiaMode.GUARD) {
                return false;
            }
        }
        if (this.unit instanceof VillageDruidEntity druid) {
            VillageDruidEntity.DruidMode mode = druid.getDruidMode();
            if (druid.isCasting()
                || mode == VillageDruidEntity.DruidMode.FOLLOW
                || mode == VillageDruidEntity.DruidMode.GUARD) {
                return false;
            }
        }

        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }

        boolean cozyWeatherOrNight = this.unit.level().isDarkOutside() || this.unit.level().isRaining();
        if (!cozyWeatherOrNight && this.unit.getRandom().nextFloat() > 0.25F) {
            this.cooldownTicks = 120;
            return false;
        }

        BlockPos spot = this.findGatherSpot();
        if (spot == null) {
            this.cooldownTicks = 140;
            return false;
        }

        this.gatherPos = spot;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.gatherPos == null) {
            return false;
        }
        if (this.unit.getTarget() != null && this.unit.getTarget().isAlive()) {
            return false;
        }
        if (this.unit.isBellRallied() || this.unit.isCelebrating() || this.unit.isPassenger()) {
            return false;
        }
        if (this.unit instanceof VillageMilitiaEntity militia) {
            VillageMilitiaEntity.MilitiaMode mode = militia.getMilitiaMode();
            if (militia.isEatingFood()
                || mode == VillageMilitiaEntity.MilitiaMode.FOLLOW
                || mode == VillageMilitiaEntity.MilitiaMode.GUARD) {
                return false;
            }
        }
        if (this.unit instanceof VillageDruidEntity druid) {
            VillageDruidEntity.DruidMode mode = druid.getDruidMode();
            if (druid.isCasting()
                || mode == VillageDruidEntity.DruidMode.FOLLOW
                || mode == VillageDruidEntity.DruidMode.GUARD) {
                return false;
            }
        }
        if (this.restingPhase) {
            return this.restTicks < this.maxRestTicks;
        }
        return this.approachTicks < APPROACH_TIMEOUT;
    }

    @Override
    public void start() {
        this.approachTicks = 0;
        this.restTicks = 0;
        this.maxRestTicks = ThreadLocalRandom.current().nextInt(120, 220);
        this.restingPhase = false;
        this.socialPartner = null;

        double angle = (this.unit.getId() * 2.3999632297D) % (Math.PI * 2.0D);
        double radius = 2.2D + this.unit.getRandom().nextDouble() * 1.4D;
        this.standSpot = new Vec3(
            this.gatherPos.getX() + 0.5D + Math.cos(angle) * radius,
            this.gatherPos.getY(),
            this.gatherPos.getZ() + 0.5D + Math.sin(angle) * radius
        );
    }

    @Override
    public void stop() {
        this.unit.getNavigation().stop();
        this.gatherPos = null;
        this.standSpot = null;
        this.socialPartner = null;
        this.restingPhase = false;
        this.cooldownTicks = ThreadLocalRandom.current().nextInt(220, 380);
    }

    @Override
    public void tick() {
        if (this.gatherPos == null || this.standSpot == null) {
            return;
        }

        if (!this.restingPhase) {
            this.approachTicks++;
            double distSq = this.unit.distanceToSqr(this.standSpot);
            if (distSq <= 2.25D) {
                this.unit.getNavigation().stop();
                this.restingPhase = true;
                this.restTicks = 0;
            } else if (this.approachTicks % 12 == 1 || this.unit.getNavigation().isDone()) {
                this.unit.getNavigation().moveTo(this.standSpot.x, this.standSpot.y, this.standSpot.z, this.moveSpeed);
            }
            this.unit.getLookControl().setLookAt(
                this.gatherPos.getX() + 0.5D,
                this.gatherPos.getY() + 0.6D,
                this.gatherPos.getZ() + 0.5D,
                25.0F,
                25.0F
            );
            return;
        }

        this.restTicks++;
        if (this.restTicks % 40 == 1) {
            this.socialPartner = this.findNearbyFriendlyCompanion();
        }

        if (this.socialPartner != null && this.socialPartner.isAlive() && this.unit.distanceToSqr(this.socialPartner) <= 36.0D) {
            this.unit.getLookControl().setLookAt(this.socialPartner, 20.0F, 20.0F);
            if (this.restTicks % 65 == 20) {
                this.unit.playSound(SoundEvents.VILLAGER_AMBIENT, 0.55F, 0.95F + this.unit.getRandom().nextFloat() * 0.2F);
                if (this.unit.level() instanceof ServerLevel serverLevel && this.unit.getRandom().nextFloat() < 0.45F) {
                    serverLevel.sendParticles(
                        ParticleTypes.HAPPY_VILLAGER,
                        this.unit.getX(),
                        this.unit.getEyeY() + 0.25D,
                        this.unit.getZ(),
                        2,
                        0.2D,
                        0.15D,
                        0.2D,
                        0.01D
                    );
                }
            }
        } else {
            this.unit.getLookControl().setLookAt(
                this.gatherPos.getX() + 0.5D,
                this.gatherPos.getY() + 0.5D,
                this.gatherPos.getZ() + 0.5D,
                18.0F,
                18.0F
            );
        }
    }

    private LivingEntity findNearbyFriendlyCompanion() {
        AABB box = this.unit.getBoundingBox().inflate(5.5D);
        List<LivingEntity> buddies = this.unit.level().getEntitiesOfClass(
            LivingEntity.class,
            box,
            entity -> entity != this.unit
                && entity.isAlive()
                && (entity instanceof VillageMilitiaEntity
                    || entity instanceof VillageDruidEntity
                    || entity instanceof AbstractVillager)
        );
        if (buddies.isEmpty()) {
            return null;
        }
        return buddies.get(this.unit.getRandom().nextInt(buddies.size()));
    }

    private BlockPos findGatherSpot() {
        BlockPos origin = this.unit.blockPosition();
        BlockPos bestCampfire = null;
        double bestCampfireDist = Double.MAX_VALUE;
        BlockPos bestBell = null;
        double bestBellDist = Double.MAX_VALUE;

        for (BlockPos pos : BlockPos.betweenClosed(
            origin.offset(-SEARCH_RADIUS, -3, -SEARCH_RADIUS),
            origin.offset(SEARCH_RADIUS, 3, SEARCH_RADIUS)
        )) {
            BlockState state = this.unit.level().getBlockState(pos);
            if ((state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE))
                && state.hasProperty(CampfireBlock.LIT)
                && state.getValue(CampfireBlock.LIT)) {
                double d = pos.distSqr(origin);
                if (d < bestCampfireDist) {
                    bestCampfireDist = d;
                    bestCampfire = pos.immutable();
                }
            } else if (state.is(Blocks.BELL)) {
                double d = pos.distSqr(origin);
                if (d < bestBellDist) {
                    bestBellDist = d;
                    bestBell = pos.immutable();
                }
            }
        }

        return bestCampfire != null ? bestCampfire : bestBell;
    }
}
