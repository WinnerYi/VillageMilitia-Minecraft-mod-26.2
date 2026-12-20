package com.example.examplemod.ai.militia;

import com.example.examplemod.entity.VillageMilitiaEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;

public class MilitiaProtectOwnerGoal extends TargetGoal {
    private static final int RETALIATION_DURATION_TICKS = 100;
    private final VillageMilitiaEntity militia;
    private LivingEntity attackerOrTarget;
    private int lastHurtByTimestamp;
    private int lastHurtMobTimestamp;
    private int retaliationTicks;
    private boolean triggeredByHurtBy;

    public MilitiaProtectOwnerGoal(VillageMilitiaEntity militia) {
        super(militia, false);
        this.militia = militia;
    }

    @Override
    public boolean canUse() {
        if (this.militia.getMilitiaMode() == VillageMilitiaEntity.MilitiaMode.IDLE) {
            return false;
        }
        Player owner = this.militia.getOwner();
        if (owner == null) {
            return false;
        }

        LivingEntity hurtByCandidate = owner.getLastHurtByMob();
        int hurtByTimestamp = owner.getLastHurtByMobTimestamp();
        if (hurtByCandidate != null
            && hurtByTimestamp != this.lastHurtByTimestamp
            && isValidCandidate(hurtByCandidate, owner)) {
            this.attackerOrTarget = hurtByCandidate;
            this.triggeredByHurtBy = true;
            return true;
        }

        LivingEntity hurtMobCandidate = owner.getLastHurtMob();
        int hurtMobTimestamp = owner.getLastHurtMobTimestamp();
        if (hurtMobCandidate != null
            && hurtMobTimestamp != this.lastHurtMobTimestamp
            && isValidCandidate(hurtMobCandidate, owner)) {
            this.attackerOrTarget = hurtMobCandidate;
            this.triggeredByHurtBy = false;
            return true;
        }

        return false;
    }

    private boolean isValidCandidate(LivingEntity candidate, Player owner) {
        if (!candidate.isAlive() || !candidate.isAttackable() || candidate.isSpectator()) {
            return false;
        }
        if (this.militia.distanceToSqr(candidate) > 256.0D || owner.distanceToSqr(candidate) > 256.0D) {
            return false;
        }
        return !isFriendlyFire(candidate, owner);
    }

    @Override
    public boolean canContinueToUse() {
        if (this.militia.getMilitiaMode() == VillageMilitiaEntity.MilitiaMode.IDLE) {
            return false;
        }
        LivingEntity target = this.mob.getTarget();
        Player owner = this.militia.getOwner();
        return this.retaliationTicks-- > 0
            && target != null
            && target.isAlive()
            && owner != null
            && !this.isFriendlyFire(target, owner);
    }

    private boolean isFriendlyFire(LivingEntity target, Player owner) {
        return this.militia.isFriendlyTarget(target)
            || target instanceof Player targetPlayer && !owner.canHarmPlayer(targetPlayer);
    }

    @Override
    public void start() {
        this.mob.setTarget(this.attackerOrTarget);
        this.retaliationTicks = RETALIATION_DURATION_TICKS;

        Player owner = this.militia.getOwner();
        if (owner != null) {
            if (this.triggeredByHurtBy) {
                this.lastHurtByTimestamp = owner.getLastHurtByMobTimestamp();
            } else {
                this.lastHurtMobTimestamp = owner.getLastHurtMobTimestamp();
            }
        }

        super.start();
    }
}