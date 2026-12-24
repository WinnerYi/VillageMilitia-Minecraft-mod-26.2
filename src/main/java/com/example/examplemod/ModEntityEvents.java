package com.example.examplemod;

import com.example.examplemod.ai.common.VillagerSupplyMilitiaGoal;
import com.example.examplemod.ai.druid.DruidSpellGoal;
import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.entity.VillageMilitiaEntity;
import com.example.examplemod.entity.VillageUnit;

import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.EnumSet;


@EventBusSubscriber(modid = ExampleMod.MODID)
public class ModEntityEvents {
    private static final String NATURAL_SPAWN_CHECKED_TAG = "village_militia_natural_checked";

    private static boolean isVillageUnit(LivingEntity entity) {
        return entity instanceof VillageMilitiaEntity
            || entity instanceof VillageDruidEntity;
    }

   
    public static class ForceTargetGuardGoal extends Goal {
        private final Mob mob;
        private final double range = 16.0D; 

        public ForceTargetGuardGoal(Mob mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

       
        @Override
        public boolean canUse() {
            
            if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
                return false;
            }

            
            java.util.List<LivingEntity> targets = this.mob.level().getEntitiesOfClass(
                LivingEntity.class,
                this.mob.getBoundingBox().inflate(range, 4.0D, range),
                entity -> entity.isAlive()
                    && isVillageUnit(entity)
            );

            if (!targets.isEmpty()) {
                
                this.mob.setTarget(targets.get(0));
                return true;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity currentTarget = this.mob.getTarget();
            return currentTarget != null
                && isVillageUnit(currentTarget)
                && currentTarget.isAlive();
        }
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

      
        if (event.getEntity() instanceof LivingEntity livingEntity
            && isVillageUnit(livingEntity)) {
            return;
        }

       
        if (event.getEntity() instanceof Zombie zombie) {
            zombie.targetSelector.addGoal(1, new ForceTargetGuardGoal(zombie));
        }

        
        if (event.getEntity() instanceof Raider raider) {
            raider.targetSelector.addGoal(1, new ForceTargetGuardGoal(raider));
        }

        if (event.getEntity() instanceof Wolf wolf
            && DruidSpellGoal.isCombatSummonedAlly(wolf)) {
            DruidSpellGoal.attachSummonedTargetGoal(wolf);
        }

        if (event.getEntity() instanceof Allay allay
            && DruidSpellGoal.isIdleSummonedCompanion(allay)
            && !Boolean.TRUE.equals(allay.getData(ExampleMod.SUMMONED_IDLE_COMPANION))) {
            allay.setData(ExampleMod.SUMMONED_IDLE_COMPANION, true);
        }

        // 農夫與屠夫村民有機率對附近民兵投擲麵包或熟肉補給
        if (event.getEntity() instanceof Villager villager && !villager.isBaby()) {
            boolean alreadyAttached = villager.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof VillagerSupplyMilitiaGoal);
            if (!alreadyAttached) {
                villager.goalSelector.addGoal(5, new VillagerSupplyMilitiaGoal(villager));
            }
        }

        // 村莊自然生成：當成年村民首次載入村莊時，依機率自然生成 1~2 名未僱傭民兵與至多 1 名德魯伊
        if (event.getEntity() instanceof Villager villager
            && !villager.isBaby()
            && !villager.entityTags().contains(NATURAL_SPAWN_CHECKED_TAG)
            && event.getLevel() instanceof ServerLevel serverLevel) {
            villager.addTag(NATURAL_SPAWN_CHECKED_TAG);
            tryNaturalVillageSpawn(serverLevel, villager);
        }
    }

    private static void tryNaturalVillageSpawn(ServerLevel serverLevel, Villager villager) {
        BlockPos pos = villager.blockPosition();
        boolean inVillage = serverLevel.isVillage(pos)
            || serverLevel.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE).isValid();
        if (!inVillage) {
            return;
        }

        AABB villageArea = villager.getBoundingBox().inflate(56.0D, 24.0D, 56.0D);
        int militiaCount = serverLevel.getEntitiesOfClass(VillageMilitiaEntity.class, villageArea, LivingEntity::isAlive).size();
        int druidCount = serverLevel.getEntitiesOfClass(VillageDruidEntity.class, villageArea, LivingEntity::isAlive).size();

        RandomSource random = serverLevel.getRandom();
        if (militiaCount < 2 && random.nextFloat() < 0.28F) {
            VillageMilitiaEntity militia = ModEntities.VILLAGE_MILITIA.get().create(
                serverLevel,
                null,
                pos,
                net.minecraft.world.entity.EntitySpawnReason.NATURAL,
                false,
                false
            );
            if (militia != null) {
                double offsetX = (random.nextDouble() - 0.5D) * 3.0D;
                double offsetZ = (random.nextDouble() - 0.5D) * 3.0D;
                militia.setPos(villager.getX() + offsetX, villager.getY(), villager.getZ() + offsetZ);
                militia.setYRot(random.nextFloat() * 360.0F);
                militia.setBiomeType(extractVillagerBiomeType(villager, serverLevel, pos));
                equipNaturalMilitiaLoadout(militia, random);
                serverLevel.addFreshEntity(militia);
            }
            return;
        }

        if (druidCount < 1 && random.nextFloat() < 0.14F) {
            VillageDruidEntity druid = ModEntities.VILLAGE_DRUID.get().create(
                serverLevel,
                null,
                pos,
                net.minecraft.world.entity.EntitySpawnReason.NATURAL,
                false,
                false
            );
            if (druid != null) {
                double offsetX = (random.nextDouble() - 0.5D) * 3.0D;
                double offsetZ = (random.nextDouble() - 0.5D) * 3.0D;
                druid.setPos(villager.getX() + offsetX, villager.getY(), villager.getZ() + offsetZ);
                druid.setYRot(random.nextFloat() * 360.0F);
                druid.setBiomeType(extractVillagerBiomeType(villager, serverLevel, pos));
                serverLevel.addFreshEntity(druid);
            }
        }
    }

    private static String extractVillagerBiomeType(Villager villager, ServerLevel serverLevel, BlockPos pos) {
        return villager.getVillagerData().type().unwrapKey()
            .map(key -> key.identifier().getPath())
            .orElseGet(() -> net.minecraft.world.entity.npc.villager.VillagerType.byBiome(serverLevel.getBiome(pos)).identifier().getPath());
    }

    private static void equipNaturalMilitiaLoadout(VillageMilitiaEntity militia, RandomSource random) {
        militia.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        float roll = random.nextFloat();
        if (roll < 0.45F) {
            militia.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            if (random.nextFloat() < 0.45F) {
                militia.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
        } else if (roll < 0.72F) {
            militia.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            if (random.nextFloat() < 0.35F) {
                militia.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
        } else if (roll < 0.90F) {
            militia.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        } else {
            militia.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        }
        militia.setRationStack(new ItemStack(Items.BREAD, 1 + random.nextInt(3)));
    }


    @SubscribeEvent
    public static void onVillagerInteract(PlayerInteractEvent.EntityInteract event) {
        // 避免玩家誤把貴重物品交給長老暫時召喚的悅靈（或在唱片機旁無限複製）
        if (event.getTarget() instanceof Allay allay && DruidSpellGoal.isIdleSummonedCompanion(allay)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }

        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Player player = event.getEntity();
        ItemStack mainHandItem = player.getMainHandItem();

        if (player.isShiftKeyDown()) {
            if (event.getTarget() instanceof Villager villager) {
                boolean isNone = villager.getVillagerData().profession().is(VillagerProfession.NONE);

                if (isNone && !villager.isBaby()
                    && (mainHandItem.is(Items.IRON_HELMET) || mainHandItem.is(Items.GOLDEN_APPLE))) {
                    if (event.getLevel().isClientSide()) {
                        event.setCancellationResult(InteractionResult.SUCCESS);
                        event.setCanceled(true);
                        return;
                    }
                    ServerLevel serverLevel = (ServerLevel) event.getLevel();
                    BlockPos spawnPos = villager.blockPosition();
                    if (mainHandItem.is(Items.IRON_HELMET)) {
                        VillageMilitiaEntity militia = ModEntities.VILLAGE_MILITIA.get().create(
                            serverLevel, null, spawnPos,
                            net.minecraft.world.entity.EntitySpawnReason.SPAWNER,
                            false, false
                        );

                        if (militia != null) {
                            militia.setPos(villager.getX(), villager.getY(), villager.getZ());
                            militia.setYRot(villager.getYRot());
                            militia.setXRot(villager.getXRot());
                            militia.setYHeadRot(villager.getYRot());
                            militia.setBiomeType(extractVillagerBiomeType(villager, serverLevel, spawnPos));
                            
                            serverLevel.addFreshEntity(militia);
                            villager.discard();

                            if (!player.getAbilities().instabuild) {
                                mainHandItem.shrink(1);
                            }

                            serverLevel.playSound(null, spawnPos, SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 0.8F);

                            event.setCancellationResult(InteractionResult.SUCCESS);
                            event.setCanceled(true);
                        }
                    } 
                    // 🎯 2. 金蘋果 -> 轉化為德魯伊 (Village Druid)
                    else if (mainHandItem.is(Items.GOLDEN_APPLE)) {
                        // ⚠️ 請確保 ModEntities.VILLAGE_DRUID 指向你的德魯伊 DeferredHolder / Supplier
                        var druid = ModEntities.VILLAGE_DRUID.get().create(
                            serverLevel, null, spawnPos,
                            net.minecraft.world.entity.EntitySpawnReason.SPAWNER,
                            false, false
                        );

                        if (druid != null) {
                            druid.setPos(villager.getX(), villager.getY(), villager.getZ());
                            druid.setYRot(villager.getYRot());
                            druid.setXRot(villager.getXRot());
                            druid.setYHeadRot(villager.getYRot());
                            druid.setBiomeType(extractVillagerBiomeType(villager, serverLevel, spawnPos));

                            serverLevel.addFreshEntity(druid);
                            villager.discard();

                        
                            if (!player.getAbilities().instabuild) {
                                mainHandItem.shrink(1);
                            }
                            serverLevel.playSound(null, spawnPos, SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.NEUTRAL, 1.0F, 1.0F);

                            event.setCancellationResult(InteractionResult.SUCCESS);
                            event.setCanceled(true);
                        }
                    }
                }
            }
        }
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onVillageMembersHurt(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }

        if (victim instanceof AbstractVillager || victim instanceof IronGolem) {
            if (event.getSource().getEntity() instanceof LivingEntity attacker) {
                if (VillageMilitiaEntity.isFriendlyEntity(attacker)
                    || (attacker instanceof Player player && (player.isCreative() || player.isSpectator()))) {
                    return;
                }
                
                net.minecraft.world.phys.AABB alertArea = victim.getBoundingBox().inflate(32.0D);
                java.util.List<LivingEntity> nearbyUnits = victim.level().getEntitiesOfClass(
                    LivingEntity.class,
                    alertArea
                );
                
                // 讓所有附近的村莊單位把兇手設為第一攻擊目標
                for (LivingEntity unit : nearbyUnits) {
                    if (isVillageUnit(unit)
                        && unit instanceof Mob mob
                        && (mob.getTarget() == null || mob.getTarget() != attacker)) {
                        mob.setTarget(attacker);
                    }
                }
            }
        }
    }



    @net.neoforged.bus.api.SubscribeEvent
    public static void onMilitiaHurt(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity livingEntity
            && !livingEntity.level().isClientSide()
            && isVillageUnit(livingEntity)
            && livingEntity instanceof Mob villageUnit) {
           
            if (event.getSource().getEntity() instanceof LivingEntity attacker) {
                if (VillageMilitiaEntity.isFriendlyEntity(attacker)
                    || (attacker instanceof Player player && (player.isCreative() || player.isSpectator()))) {
                    return;
                }
            
                net.minecraft.world.phys.AABB searchArea = villageUnit.getBoundingBox().inflate(16.0D);
                java.util.List<IronGolem> golems =
                    villageUnit.level().getEntitiesOfClass(IronGolem.class, searchArea);

                
                for (IronGolem golem : golems) {
                    if (attacker != golem) {
                        golem.setTarget(attacker);
                    }
                }

                // 民兵 × 德魯伊默契：當德魯伊遇襲時，附近民兵立刻回防保護德魯伊！
                if (villageUnit instanceof VillageDruidEntity) {
                    AABB guardArea = villageUnit.getBoundingBox().inflate(20.0D);
                    java.util.List<VillageMilitiaEntity> nearbyMilitias =
                        villageUnit.level().getEntitiesOfClass(VillageMilitiaEntity.class, guardArea);
                    for (VillageMilitiaEntity militia : nearbyMilitias) {
                        if (militia.isAlive()
                            && (militia.getTarget() == null
                                || !militia.getTarget().isAlive()
                                || militia.distanceToSqr(attacker) < militia.distanceToSqr(militia.getTarget()))) {
                            militia.setTarget(attacker);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onBellRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getLevel().isClientSide()) {
            return;
        }
        BlockPos bellPos = event.getPos();
        if (!event.getLevel().getBlockState(bellPos).is(Blocks.BELL)) {
            return;
        }
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            rallyVillageDefenders(serverLevel, bellPos, event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onBellShotByProjectile(ProjectileImpactEvent event) {
        if (event.getProjectile().level().isClientSide()) {
            return;
        }
        HitResult hit = event.getRayTraceResult();
        if (hit instanceof BlockHitResult blockHit
            && event.getProjectile().level() instanceof ServerLevel serverLevel) {
            BlockPos bellPos = blockHit.getBlockPos();
            if (serverLevel.getBlockState(bellPos).is(Blocks.BELL)) {
                Player shooter = event.getProjectile().getOwner() instanceof Player p ? p : null;
                rallyVillageDefenders(serverLevel, bellPos, shooter);
            }
        }
    }

    private static void rallyVillageDefenders(ServerLevel serverLevel, BlockPos bellPos, @javax.annotation.Nullable Player ringer) {
        AABB rallyArea = AABB.ofSize(Vec3.atCenterOf(bellPos), 96.0D, 48.0D, 96.0D);
        int militiaCount = 0;
        int druidCount = 0;

        for (LivingEntity entity : serverLevel.getEntitiesOfClass(LivingEntity.class, rallyArea)) {
            if (!entity.isAlive() || !(entity instanceof VillageUnit unit)) {
                continue;
            }
            if (ringer != null && entity instanceof VillageMilitiaEntity militia
                && !militia.canBeAccessedBy(ringer)) {
                continue;
            }
            if (ringer != null && entity instanceof VillageDruidEntity druid
                && !druid.canBeAccessedBy(ringer)) {
                continue;
            }
            unit.triggerBellRally(bellPos, 300);
            if (entity instanceof VillageMilitiaEntity) {
                militiaCount++;
            } else if (entity instanceof VillageDruidEntity) {
                druidCount++;
            }
        }

        if (militiaCount + druidCount > 0) {
            serverLevel.playSound(
                null,
                bellPos,
                SoundEvents.VILLAGER_YES,
                SoundSource.NEUTRAL,
                1.0F,
                0.95F
            );
            if (ringer != null) {
                ringer.sendOverlayMessage(
                    Component.translatable("message.village_militia.bell_rally", militiaCount, druidCount)
                );
            }
        }
    }

    @SubscribeEvent
    public static void onHostileDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide() || !(dead.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        // 老兵軍階＆擊殺戰績：記錄民兵擊殺任意敵對怪物
        if (dead instanceof Monster && event.getSource().getEntity() instanceof VillageMilitiaEntity killer && killer.isAlive()) {
            killer.recordKill(serverLevel);
        }

        if (!(dead instanceof Raider)) {
            return;
        }

        // 若周圍 24 格內已無其他存活劫掠者，周圍的民兵與德魯伊歡呼慶祝！
        AABB checkArea = dead.getBoundingBox().inflate(24.0D);
        java.util.List<Raider> remainingRaiders = serverLevel.getEntitiesOfClass(
            Raider.class,
            checkArea,
            raider -> raider != dead && raider.isAlive()
        );
        if (!remainingRaiders.isEmpty()) {
            return;
        }

        boolean bigVictory = dead instanceof Ravager || dead instanceof Evoker;
        AABB celebrateArea = dead.getBoundingBox().inflate(20.0D);
        boolean fireworkLaunched = false;

        for (LivingEntity entity : serverLevel.getEntitiesOfClass(LivingEntity.class, celebrateArea)) {
            if (entity.isAlive() && entity instanceof VillageUnit unit) {
                boolean launchNow = bigVictory && !fireworkLaunched;
                unit.triggerCelebration(bigVictory ? 100 : 65, launchNow);
                if (launchNow) {
                    fireworkLaunched = true;
                }
            }
        }
    }
}