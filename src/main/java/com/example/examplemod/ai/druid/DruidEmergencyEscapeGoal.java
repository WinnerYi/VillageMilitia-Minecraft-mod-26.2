package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

public class DruidEmergencyEscapeGoal extends Goal {
    private static final float HEALTH_THRESHOLD = 0.40F;
    private static final int LEVITATION_DURATION = 38;
    private static final int INVISIBILITY_DURATION = LEVITATION_DURATION;
    private static final int SLOW_FALLING_DURATION = 95;
    private static final int SPEED_DURATION = 80;
    private static final int GLIDE_TICKS = 10;
    private static final int COOLDOWN_DURATION = 200;

    private final VillageDruidEntity druid;
    private int cooldownTicks;
    private int escapeTicks;
    private Vec3 escapeDir = Vec3.ZERO;

    public DruidEmergencyEscapeGoal(VillageDruidEntity druid) {
        this.druid = druid;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private LivingEntity getThreat() {
        LivingEntity lastHurt = this.druid.getLastHurtByMob();
        if (lastHurt != null && lastHurt.isAlive() && this.druid.distanceToSqr(lastHurt) <= 256.0D) {
            return lastHurt;
        }
        LivingEntity target = this.druid.getTarget();
        return target != null && target.isAlive() ? target : null;
    }

    @Override
    public boolean canUse() {
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }
        if (this.druid.getHealth() > this.druid.getMaxHealth() * HEALTH_THRESHOLD) {
            return false;
        }
        if (this.druid.hasEffect(MobEffects.INVISIBILITY)) {
            return false;
        }
        return this.getThreat() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return this.escapeTicks < GLIDE_TICKS && this.druid.isAlive();
    }

    @Override
    public void start() {
        this.escapeTicks = 0;
        this.druid.setCasting(false);
        this.druid.getNavigation().stop();

        this.druid.addEffect(new MobEffectInstance(
            MobEffects.INVISIBILITY,
            INVISIBILITY_DURATION,
            0,
            false,
            false
        ));
        // 短促有力的浮空 II（約 1.1 秒），迅速拉開高度而不像氣球慢飄
        this.druid.addEffect(new MobEffectInstance(
            MobEffects.LEVITATION,
            LEVITATION_DURATION,
            1,
            false,
            false
        ));
        this.druid.addEffect(new MobEffectInstance(
            MobEffects.SLOW_FALLING,
            SLOW_FALLING_DURATION,
            0,
            false,
            false
        ));
        this.druid.addEffect(new MobEffectInstance(
            MobEffects.SPEED,
            SPEED_DURATION,
            1,
            false,
            false
        ));

        LivingEntity threat = this.getThreat();
        if (threat != null) {
            Vec3 away = this.druid.position().subtract(threat.position());
            Vec3 horiz = new Vec3(away.x, 0.0D, away.z);
            this.escapeDir = horiz.lengthSqr() > 0.001D
                ? horiz.normalize()
                : new Vec3(this.druid.getRandom().nextDouble() - 0.5D, 0.0D, this.druid.getRandom().nextDouble() - 0.5D).normalize();
        } else {
            this.escapeDir = Vec3.ZERO;
        }

        // 立刻向後上方閃避拉開距離（適度後撤約 4~5 格）
        this.druid.setDeltaMovement(
            this.escapeDir.x * 0.32D,
            0.42D,
            this.escapeDir.z * 0.32D
        );
        this.druid.needsSync = true;

        this.druid.playSound(SoundEvents.BREEZE_JUMP, 0.9F, 1.25F);

        if (this.druid.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.CLOUD,
                this.druid.getX(),
                this.druid.getY(0.5D),
                this.druid.getZ(),
                18,
                0.4D,
                0.5D,
                0.4D,
                0.08D
            );
            serverLevel.sendParticles(
                ParticleTypes.WHITE_SMOKE,
                this.druid.getX(),
                this.druid.getY(0.5D),
                this.druid.getZ(),
                22,
                0.45D,
                0.65D,
                0.45D,
                0.05D
            );

            // 煙霧隱身當下讓周圍鎖定德魯伊的敵人短暫失去目標
            List<Mob> attackers = serverLevel.getEntitiesOfClass(
                Mob.class,
                this.druid.getBoundingBox().inflate(16.0D),
                mob -> mob.isAlive() && mob.getTarget() == this.druid
            );
            for (Mob attacker : attackers) {
                attacker.setTarget(null);
            }
        }

        this.cooldownTicks = COOLDOWN_DURATION;
    }

    @Override
    public void tick() {
        this.escapeTicks++;
        // 升空初期給予輕微水平滑翔推力，避免過度向後飛太遠
        if (this.escapeDir.lengthSqr() > 0.01D && this.escapeTicks <= 8) {
            Vec3 vel = this.druid.getDeltaMovement();
            this.druid.setDeltaMovement(
                vel.x * 0.72D + this.escapeDir.x * 0.08D,
                vel.y,
                vel.z * 0.72D + this.escapeDir.z * 0.08D
            );
            this.druid.needsSync = true;
        }
    }

    @Override
    public void stop() {
        LivingEntity threat = this.getThreat();
        if (threat != null) {
            Vec3 escapePos = DefaultRandomPos.getPosAway(this.druid, 12, 5, threat.position());
            if (escapePos != null) {
                this.druid.getNavigation().moveTo(escapePos.x, escapePos.y, escapePos.z, 0.95D);
            }
        }
    }
}
