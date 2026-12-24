package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.entity.VillageMilitiaEntity;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;

public class DruidProtectOwnerGoal extends TargetGoal {
    private final VillageDruidEntity druid;
    private @Nullable LivingEntity ownerThreat;
    private int lastHurtTimestamp;
    private int lastAttackTimestamp;

    public DruidProtectOwnerGoal(VillageDruidEntity druid) {
        super(druid, false);
        this.druid = druid;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        Player owner = this.druid.getOwner();
        if (owner == null || !owner.isAlive()) {
            return false;
        }

        LivingEntity attacker = owner.getLastHurtByMob();
        int hurtTime = owner.getLastHurtByMobTimestamp();
        if (hurtTime != this.lastHurtTimestamp && this.isValidThreat(attacker, owner)) {
            this.ownerThreat = attacker;
            this.lastHurtTimestamp = hurtTime;
            return true;
        }

        LivingEntity victim = owner.getLastHurtMob();
        int attackTime = owner.getLastHurtMobTimestamp();
        if (attackTime != this.lastAttackTimestamp && this.isValidThreat(victim, owner)) {
            this.ownerThreat = victim;
            this.lastAttackTimestamp = attackTime;
            return true;
        }

        return false;
    }

    private boolean isValidThreat(@Nullable LivingEntity entity, Player owner) {
        if (entity == null || !entity.isAlive() || entity == owner || entity == this.druid) {
            return false;
        }
        if (VillageMilitiaEntity.isFriendlyEntity(entity)) {
            return false;
        }
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return this.druid.distanceToSqr(entity) <= 24.0D * 24.0D;
    }

    @Override
    public void start() {
        this.mob.setTarget(this.ownerThreat);
        super.start();
    }
}
