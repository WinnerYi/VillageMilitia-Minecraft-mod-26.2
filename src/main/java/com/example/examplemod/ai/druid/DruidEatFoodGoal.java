package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public class DruidEatFoodGoal extends Goal {
    private static final int EAT_DURATION_TICKS = 32;
    private static final int POST_EAT_COOLDOWN_TICKS = 70;
    private static final float COMBAT_HEAL_THRESHOLD = 0.55F;
    private static final float IDLE_HEAL_THRESHOLD = 0.85F;

    private final VillageDruidEntity druid;
    private @Nullable InteractionHand eatingHand;
    private int eatTicks;
    private int cooldownTicks;
    private int repathCooldown;

    public DruidEatFoodGoal(VillageDruidEntity druid) {
        this.druid = druid;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private @Nullable InteractionHand findFoodHand() {
        ItemStack offHand = this.druid.getOffhandItem();
        if (!offHand.isEmpty() && offHand.has(DataComponents.FOOD)) {
            return InteractionHand.OFF_HAND;
        }
        ItemStack mainHand = this.druid.getMainHandItem();
        if (!mainHand.isEmpty() && mainHand.has(DataComponents.FOOD)) {
            return InteractionHand.MAIN_HAND;
        }
        return null;
    }

    @Override
    public boolean canUse() {
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }

        InteractionHand hand = this.findFoodHand();
        if (hand == null) {
            return false;
        }

        LivingEntity target = this.druid.getTarget();
        boolean inCombat = target != null && target.isAlive();
        float threshold = inCombat ? COMBAT_HEAL_THRESHOLD : IDLE_HEAL_THRESHOLD;
        return this.druid.getHealth() <= this.druid.getMaxHealth() * threshold;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.eatingHand == null) {
            return false;
        }
        ItemStack food = this.druid.getItemInHand(this.eatingHand);
        return this.eatTicks < EAT_DURATION_TICKS
            && this.druid.isAlive()
            && this.druid.getHealth() < this.druid.getMaxHealth()
            && !food.isEmpty()
            && food.has(DataComponents.FOOD);
    }

    @Override
    public void start() {
        this.eatTicks = 0;
        this.repathCooldown = 0;
        this.eatingHand = this.findFoodHand();
        this.druid.setCasting(false);
        this.druid.getNavigation().stop();
        if (this.eatingHand != null) {
            this.druid.setEatingFood(true, this.eatingHand);
        }
    }

    @Override
    public void stop() {
        this.druid.setEatingFood(false, InteractionHand.MAIN_HAND);
        this.eatingHand = null;
        this.eatTicks = 0;
        this.repathCooldown = 0;
        this.druid.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.eatingHand == null) {
            return;
        }
        ItemStack food = this.druid.getItemInHand(this.eatingHand);
        if (food.isEmpty() || !food.has(DataComponents.FOOD)) {
            return;
        }

        this.eatTicks++;

        LivingEntity target = this.druid.getTarget();
        if (target != null && target.isAlive()) {
            this.druid.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (this.druid.distanceTo(target) < 11.0D && this.repathCooldown-- <= 0) {
                this.repathCooldown = 8;
                Vec3 away = DefaultRandomPos.getPosAway(this.druid, 10, 4, target.position());
                if (away != null) {
                    this.druid.getNavigation().moveTo(away.x, away.y, away.z, 0.78D);
                }
            }
        }

        if (this.eatTicks % 4 == 0) {
            this.druid.playSound(
                SoundEvents.GENERIC_EAT.value(),
                0.7F,
                0.85F + this.druid.getRandom().nextFloat() * 0.3F
            );
            if (this.druid.level() instanceof ServerLevel serverLevel) {
                Vec3 look = this.druid.getLookAngle().scale(0.35D);
                serverLevel.sendParticles(
                    new ItemParticleOption(ParticleTypes.ITEM, food.getItem()),
                    this.druid.getX() + look.x,
                    this.druid.getEyeY() - 0.14D,
                    this.druid.getZ() + look.z,
                    6,
                    0.12D,
                    0.08D,
                    0.12D,
                    0.04D
                );
            }
        }

        if (this.eatTicks >= EAT_DURATION_TICKS) {
            this.finishEating(this.eatingHand, food);
            this.cooldownTicks = POST_EAT_COOLDOWN_TICKS;
        }
    }

    private void finishEating(InteractionHand hand, ItemStack food) {
        FoodProperties foodProps = food.get(DataComponents.FOOD);
        if (foodProps == null) {
            return;
        }

        ItemStack eatenCopy = food.copyWithCount(1);
        food.shrink(1);
        if (food.isEmpty()) {
            this.druid.setItemInHand(hand, ItemStack.EMPTY);
        }

        float healAmount = Math.max(3.0F, foodProps.nutrition() * 1.1F);
        this.druid.heal(healAmount);

        if (eatenCopy.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            this.druid.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
            this.druid.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 2));
            this.druid.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 600, 0));
            this.druid.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
        } else if (eatenCopy.is(Items.GOLDEN_APPLE)) {
            this.druid.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
            this.druid.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 0));
        } else if (foodProps.nutrition() >= 5) {
            this.druid.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 0));
            this.druid.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0));
        } else {
            this.druid.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 0));
        }

        this.druid.playSound(
            SoundEvents.PLAYER_BURP,
            0.55F,
            0.95F + this.druid.getRandom().nextFloat() * 0.15F
        );

        if (this.druid.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                ParticleTypes.HEART,
                this.druid.getX(),
                this.druid.getEyeY() + 0.25D,
                this.druid.getZ(),
                6,
                0.35D,
                0.35D,
                0.35D,
                0.04D
            );
            serverLevel.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                this.druid.getX(),
                this.druid.getY(0.6D),
                this.druid.getZ(),
                8,
                0.4D,
                0.45D,
                0.4D,
                0.03D
            );
        }
    }
}
