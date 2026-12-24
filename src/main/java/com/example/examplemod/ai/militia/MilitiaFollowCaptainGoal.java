package com.example.examplemod.ai.militia;

import com.example.examplemod.entity.VillageMilitiaEntity;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

public class MilitiaFollowCaptainGoal extends Goal {
    private static final double SEARCH_RANGE = 24.0D;
    private static final double MAX_LEASH_RANGE_SQ = 28.0D * 28.0D;
    private static final double START_FOLLOW_DIST_SQ = 5.5D * 5.5D;
    private static final double STOP_FOLLOW_DIST_SQ = 2.8D * 2.8D;

    private final VillageMilitiaEntity mob;
    private final double speedModifier;
    private @Nullable VillageMilitiaEntity captain;
    private int repathTicks;
    private int checkCooldown;

    public MilitiaFollowCaptainGoal(VillageMilitiaEntity mob, double speedModifier) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private Mob getMover() {
        if (this.mob.isPassenger() && this.mob.getVehicle() instanceof Mob vehicle) {
            return vehicle;
        }
        return this.mob;
    }

    private boolean isSelfEligible() {
        return this.mob.isAlive()
            && this.mob.getMilitiaMode() == VillageMilitiaEntity.MilitiaMode.IDLE
            && this.mob.getRank() != VillageMilitiaEntity.MilitiaRank.CAPTAIN
            && (this.mob.getTarget() == null || !this.mob.getTarget().isAlive())
            && !this.mob.isBellRallied()
            && !this.mob.isEatingFood()
            && !this.mob.isCelebrating();
    }

    private boolean isCaptainEligible(@Nullable VillageMilitiaEntity candidate) {
        return candidate != null
            && candidate != this.mob
            && candidate.isAlive()
            && candidate.getRank() == VillageMilitiaEntity.MilitiaRank.CAPTAIN
            && candidate.getMilitiaMode() == VillageMilitiaEntity.MilitiaMode.IDLE
            && (candidate.getTarget() == null || !candidate.getTarget().isAlive())
            && !candidate.isBellRallied();
    }

    private static int getMaxSquadSize(VillageMilitiaEntity captain) {
        // 每個隊長自然帶 4~5 名民兵
        return 4 + (Math.abs(captain.getUUID().hashCode()) % 2);
    }

    private int countOtherFollowers(VillageMilitiaEntity candidate) {
        UUID captainId = candidate.getUUID();
        List<VillageMilitiaEntity> nearby = this.mob.level().getEntitiesOfClass(
            VillageMilitiaEntity.class,
            candidate.getBoundingBox().inflate(28.0D, 12.0D, 28.0D),
            other -> other != this.mob
                && other.isAlive()
                && other.getMilitiaMode() == VillageMilitiaEntity.MilitiaMode.IDLE
                && captainId.equals(other.getFollowedCaptainUuid())
        );
        return nearby.size();
    }

    private @Nullable VillageMilitiaEntity resolveOrFindCaptain() {
        UUID currentId = this.mob.getFollowedCaptainUuid();
        List<VillageMilitiaEntity> nearbyCaptains = this.mob.level().getEntitiesOfClass(
            VillageMilitiaEntity.class,
            this.mob.getBoundingBox().inflate(SEARCH_RANGE, 8.0D, SEARCH_RANGE),
            this::isCaptainEligible
        );

        if (currentId != null) {
            for (VillageMilitiaEntity c : nearbyCaptains) {
                if (c.getUUID().equals(currentId)) {
                    if (this.countOtherFollowers(c) < getMaxSquadSize(c)) {
                        return c;
                    }
                    break;
                }
            }
            // 原隊長已離開 IDLE / 超出距離 / 滿員，解除跟隨紀錄
            this.mob.setFollowedCaptainUuid(null);
        }

        nearbyCaptains.sort((a, b) -> Double.compare(this.mob.distanceToSqr(a), this.mob.distanceToSqr(b)));
        for (VillageMilitiaEntity candidate : nearbyCaptains) {
            if (this.countOtherFollowers(candidate) < getMaxSquadSize(candidate)) {
                this.mob.setFollowedCaptainUuid(candidate.getUUID());
                return candidate;
            }
        }
        return null;
    }

    private Vec3 getFormationSpot(VillageMilitiaEntity targetCaptain) {
        double angle = (this.mob.getId() * 2.3999632297D) % (Math.PI * 2.0D);
        double radius = 2.2D + (this.mob.getId() % 3) * 0.55D;
        return new Vec3(
            targetCaptain.getX() + Math.cos(angle) * radius,
            targetCaptain.getY(),
            targetCaptain.getZ() + Math.sin(angle) * radius
        );
    }

    @Override
    public boolean canUse() {
        if (!this.isSelfEligible()) {
            this.mob.setFollowedCaptainUuid(null);
            return false;
        }
        if (this.checkCooldown > 0) {
            this.checkCooldown--;
            return false;
        }
        this.checkCooldown = 12;

        VillageMilitiaEntity resolved = this.resolveOrFindCaptain();
        if (resolved == null) {
            return false;
        }

        double distSq = this.mob.distanceToSqr(resolved);
        if (distSq <= START_FOLLOW_DIST_SQ) {
            return false;
        }

        this.captain = resolved;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (!this.isSelfEligible() || !this.isCaptainEligible(this.captain)) {
            this.mob.setFollowedCaptainUuid(null);
            return false;
        }
        double distSq = this.mob.distanceToSqr(this.captain);
        if (distSq > MAX_LEASH_RANGE_SQ) {
            this.mob.setFollowedCaptainUuid(null);
            return false;
        }
        Vec3 spot = this.getFormationSpot(this.captain);
        return this.mob.distanceToSqr(spot) > STOP_FOLLOW_DIST_SQ;
    }

    @Override
    public void start() {
        this.repathTicks = 0;
    }

    @Override
    public void stop() {
        this.captain = null;
        this.getMover().getNavigation().stop();
    }

    @Override
    public void tick() {
        if (this.captain == null) {
            return;
        }

        this.mob.getLookControl().setLookAt(this.captain, 20.0F, 20.0F);
        if (this.repathTicks-- <= 0 || this.getMover().getNavigation().isDone()) {
            this.repathTicks = 12;
            Vec3 spot = this.getFormationSpot(this.captain);
            Mob mover = this.getMover();
            double speed = mover != this.mob ? this.speedModifier * 2.0D : this.speedModifier;
            mover.getNavigation().moveTo(spot.x, spot.y, spot.z, speed);
        }
    }
}
