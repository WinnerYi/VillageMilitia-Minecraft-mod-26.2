package com.example.examplemod.ai.militia;

import com.example.examplemod.entity.VillageMilitiaEntity;
import java.util.EnumSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public class MilitiaEatFoodGoal extends Goal {
    private static final int EAT_DURATION_TICKS = 32;
    private static final int POST_EAT_COOLDOWN_TICKS = 60;
    private static final float COMBAT_HEAL_THRESHOLD = 0.55F;
    private static final float IDLE_HEAL_THRESHOLD = 0.85F;

    private final VillageMilitiaEntity mob;
    private int eatTicks;
    private int cooldownTicks;
    private int repathCooldown;

    public MilitiaEatFoodGoal(VillageMilitiaEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }

        ItemStack ration = this.mob.getRationStack();
        if (ration.isEmpty() || !ration.has(DataComponents.FOOD)) {
            return false;
        }

        LivingEntity target = this.mob.getTarget();
        boolean inCombat = target != null && target.isAlive();
        float threshold = inCombat ? COMBAT_HEAL_THRESHOLD : IDLE_HEAL_THRESHOLD;
        return this.mob.getHealth() <= this.mob.getMaxHealth() * threshold;
    }

    @Override
    public boolean canContinueToUse() {
        ItemStack ration = this.mob.getRationStack();
        return this.eatTicks < EAT_DURATION_TICKS
            && this.mob.isAlive()
            && this.mob.getHealth() < this.mob.getMaxHealth()
            && !ration.isEmpty()
            && ration.has(DataComponents.FOOD);
    }

    @Override
    public void start() {
        this.eatTicks = 0;
        this.repathCooldown = 0;
        this.mob.stopUsingItem();
        this.mob.setChargingCrossbow(false);
        this.mob.setShiftKeyDown(false);
        ItemStack ration = this.mob.getRationStack();
        this.mob.setEatingFood(true, ration.copyWithCount(1));
    }

    @Override
    public void stop() {
        this.mob.setEatingFood(false, ItemStack.EMPTY);
        this.eatTicks = 0;
        this.repathCooldown = 0;
        this.mob.getNavigation().stop();
        if (this.mob.getVehicle() instanceof PathfinderMob vehicleMob) {
            vehicleMob.getNavigation().stop();
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        ItemStack ration = this.mob.getRationStack();
        if (ration.isEmpty() || !ration.has(DataComponents.FOOD)) {
            return;
        }

        this.eatTicks++;

        // Tactical retreat while eating during combat
        LivingEntity target = this.mob.getTarget();
        if (target != null && target.isAlive()) {
            this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            boolean isRiding = this.mob.isPassenger() && this.mob.getVehicle() instanceof PathfinderMob;
            PathfinderMob mover = isRiding ? (PathfinderMob) this.mob.getVehicle() : this.mob;

            if (mover.distanceTo(target) < 11.0D && this.repathCooldown-- <= 0) {
                this.repathCooldown = 8;
                Vec3 away = DefaultRandomPos.getPosAway(mover, isRiding ? 12 : 9, 4, target.position());
                if (away != null) {
                    mover.getNavigation().moveTo(away.x, away.y, away.z, isRiding ? 1.35D : 0.72D);
                }
            }
        }

        // Chewing sound and food crumbs around the mouth
        if (this.eatTicks % 4 == 0) {
            this.mob.playSound(
                SoundEvents.GENERIC_EAT.value(),
                0.7F,
                0.85F + this.mob.getRandom().nextFloat() * 0.3F
            );
            if (this.mob.level() instanceof ServerLevel serverLevel) {
                Vec3 look = this.mob.getLookAngle().scale(0.35D);
                serverLevel.sendParticles(
                    new ItemParticleOption(ParticleTypes.ITEM, ration.getItem()),
                    this.mob.getX() + look.x,
                    this.mob.getEyeY() - 0.14D,
                    this.mob.getZ() + look.z,
                    6,
                    0.12D,
                    0.08D,
                    0.12D,
                    0.04D
                );
            }
        }

        if (this.eatTicks >= EAT_DURATION_TICKS) {
            this.finishEating(ration);
            this.cooldownTicks = POST_EAT_COOLDOWN_TICKS;
        }
    }

    private void finishEating(ItemStack ration) {
        FoodProperties foodProps = ration.get(DataComponents.FOOD);
        if (foodProps == null) {
            return;
        }

        ItemStack eatenCopy = ration.copyWithCount(1);
        ration.shrink(1);
        this.mob.setRationStack(ration.isEmpty() ? ItemStack.EMPTY : ration);

        float healAmount = Math.max(3.0F, foodProps.nutrition() * 1.1F);
        this.mob.heal(healAmount);

        if (eatenCopy.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            this.mob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
            this.mob.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 2));
            this.mob.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 600, 0));
            this.mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
        } else if (eatenCopy.is(Items.GOLDEN_APPLE)) {
            this.mob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
            this.mob.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 0));
        } else if (foodProps.nutrition() >= 5) {
            // Hearty meal restores stamina & morale
            this.mob.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 0));
            this.mob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0));
        } else {
            this.mob.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 0));
        }

        this.mob.playSound(
            SoundEvents.PLAYER_BURP,
            0.55F,
            0.95F + this.mob.getRandom().nextFloat() * 0.15F
        );

        if (this.mob.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.HEART,
                this.mob.getX(),
                this.mob.getEyeY() + 0.25D,
                this.mob.getZ(),
                6,
                0.35D,
                0.35D,
                0.35D,
                0.04D
            );
            serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.mob.getX(),
                this.mob.getY(0.6D),
                this.mob.getZ(),
                8,
                0.4D,
                0.45D,
                0.4D,
                0.03D
            );
        }
    }
}
