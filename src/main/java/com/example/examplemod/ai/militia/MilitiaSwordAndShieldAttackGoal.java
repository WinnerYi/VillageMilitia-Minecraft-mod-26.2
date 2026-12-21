package com.example.examplemod.ai.militia;

import com.example.examplemod.entity.VillageMilitiaEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;

import java.util.EnumSet;
import net.minecraft.core.component.DataComponents;

public class MilitiaSwordAndShieldAttackGoal extends Goal {
    private double strafeDirection = 0.0D;
    private final VillageMilitiaEntity mob;
    private double attackCooldown = 0.0D;
    private double shieldTicks = 0.0D;
    private int retreatTicks = 0;
    private int retreatPathCooldown;

    public MilitiaSwordAndShieldAttackGoal(VillageMilitiaEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive()) {
            return false;
        }
        if (this.mob.getMainHandItem().getItem() instanceof CrossbowItem) {
            return false;
        }
        return true;
    }

    @Override
    public void start() {
        this.mob.setAggressive(true);
        this.attackCooldown = 0;
        this.shieldTicks = 0;
        this.retreatTicks = 0;
        this.retreatPathCooldown = 0;
    }

    @Override
    public void stop() {
        this.mob.setAggressive(false);
        this.mob.stopUsingItem();
        this.mob.getNavigation().stop();
        // 如果下馬了，順便確保馬也停下
        if (this.mob.getVehicle() instanceof Mob vehicleMob) {
            vehicleMob.getNavigation().stop();
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) return;

        if (this.mob.isShieldDisabled()) {
            this.shieldTicks = 0;
            if (this.mob.isUsingItem()
                && this.mob.getUsedItemHand() == InteractionHand.OFF_HAND) {
                this.mob.stopUsingItem();
            }
        }

        // 1. 視線鎖定（眼睛盯著怪）
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);

        double distanceSq = this.mob.distanceToSqr(target);
        double attackReach = this.getAttackReachSqr(target);

        if (this.attackCooldown > 0) {
            this.attackCooldown = Math.max(0, this.attackCooldown - 1.0D);
        }

       
        boolean isRiding = this.mob.isPassenger() && this.mob.getVehicle() instanceof net.minecraft.world.entity.PathfinderMob;

       
        if (this.retreatTicks > 0) {
            this.retreatTicks--;

            if (isRiding) {
                //  騎兵撤退
                net.minecraft.world.entity.PathfinderMob vehicleMob = (net.minecraft.world.entity.PathfinderMob) this.mob.getVehicle();
                if (this.retreatPathCooldown-- <= 0) {
                    this.retreatPathCooldown = 8;
                    net.minecraft.world.phys.Vec3 retreatPos = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(
                        vehicleMob, 8, 4, target.position()
                    );
                    if (retreatPos != null) {
                        vehicleMob.getNavigation().moveTo(retreatPos.x, retreatPos.y, retreatPos.z, 1.4D);
                    }
                }
            } else {
                // 步兵撤退：維持你原本的物理斜向推力
                this.mob.getNavigation().stop();
                double deltaX = this.mob.getX() - target.getX();
                double deltaZ = this.mob.getZ() - target.getZ();
                double distance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);

                if (distance > 0) {
                    double backX = deltaX / distance;
                    double backZ = deltaZ / distance;
                    double strafeX = backZ;
                    double strafeZ = -backX;

                    double backSpeed = 0.065D;
                    double strafeSpeed = 0.075D;  

                    double vecX = (backX * backSpeed) + (strafeX * strafeSpeed * this.strafeDirection);
                    double vecZ = (backZ * backSpeed) + (strafeZ * strafeSpeed * this.strafeDirection);
                    
                    this.mob.setDeltaMovement(vecX, this.mob.getDeltaMovement().y, vecZ);
                    this.mob.needsSync = true;
                }

               
                if (this.retreatTicks == 3
                    && !this.mob.isShieldDisabled()
                    && !this.mob.isUsingItem()
                    && this.mob.getOffhandItem().is(Items.SHIELD)
                    && this.mob.getRandom().nextFloat() < 0.65F) {
                    this.mob.startUsingItem(InteractionHand.OFF_HAND);
                    this.shieldTicks = 10 + this.mob.getRandom().nextInt(16);
                }
            }

        } else if (this.shieldTicks > 0) {
            // =================【 舉盾階段 】=================
            this.shieldTicks--;
            
            if (isRiding) {
                net.minecraft.world.entity.PathfinderMob vehicleMob = (net.minecraft.world.entity.PathfinderMob) this.mob.getVehicle();
                vehicleMob.getNavigation().moveTo(target, 0.3D);
            } else {
               
                this.mob.getNavigation().moveTo(target, 0.2D);
            }
            
            if (this.shieldTicks == 0) {
                this.mob.stopUsingItem(); 
            }

        } else {
            if (!this.mob.isUsingItem()
                && !this.mob.isShieldDisabled()
                && this.mob.getOffhandItem().is(Items.SHIELD)
                && distanceSq > attackReach
                && this.mob.getRandom().nextInt(40) == 0) {
                this.mob.startUsingItem(InteractionHand.OFF_HAND);
                this.shieldTicks = 8 + this.mob.getRandom().nextInt(13);
                return;
            }

            if (isRiding) {
                net.minecraft.world.entity.PathfinderMob vehicleMob = (net.minecraft.world.entity.PathfinderMob) this.mob.getVehicle();
                vehicleMob.getNavigation().moveTo(target, 1.9D);
            } else {
                //  步兵衝鋒
                this.mob.getNavigation().moveTo(target, 0.7D);
            }
            
            // 進入攻擊距離且冷卻完畢
            if (distanceSq <= attackReach && this.attackCooldown <= 0 && this.mob.getSensing().hasLineOfSight(target)) {
                this.mob.stopUsingItem();
                this.mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                if (this.mob.level() instanceof ServerLevel serverLevel) {
                    this.mob.doHurtTarget(serverLevel, target);
                }
                
                ItemStack mainHand = this.mob.getMainHandItem();

                if (mainHand.is(ItemTags.SWORDS)) {
                    this.attackCooldown = 18; 
                } else if (mainHand.is(ItemTags.AXES)) {
                    this.attackCooldown = 30; 
                } else if (mainHand.has(DataComponents.WEAPON)) {
                    this.attackCooldown = 23; // 預設 1.15 秒
                } else {
                    this.attackCooldown = 16;
                }
                

                if (isRiding) {
                    if (this.mob.getRandom().nextBoolean()) {
                        // 戰術 A
                        this.retreatTicks = 15 + this.mob.getRandom().nextInt(10); ; 
                        this.shieldTicks = 0;
                    } else {
                        // 戰術 B
                        if (!this.mob.isShieldDisabled()
                            && this.mob.getOffhandItem().is(Items.SHIELD)) {
                            this.mob.startUsingItem(InteractionHand.OFF_HAND);
                            this.shieldTicks = 20; // 舉盾 1 秒
                        }
                        this.retreatTicks = 0;
                    }
                } else {

                    if (this.mob.getMainHandItem().has(DataComponents.KINETIC_WEAPON)) {
                      
                        this.retreatTicks = 3 + this.mob.getRandom().nextInt(25);
                    } else {
                        
                        this.retreatTicks = 1 + this.mob.getRandom().nextInt(20);
                    }
                    this.shieldTicks = 0;
                    this.strafeDirection = this.mob.getRandom().nextBoolean() ? 0.7D : -0.7D;
                }
            }
        }
    }
    private double getAttackReachSqr(LivingEntity target) {
       
        if (this.mob.getMainHandItem().has(DataComponents.KINETIC_WEAPON)) {
            return 10.5D; 
        }
        return 5.8D; 
    }
}