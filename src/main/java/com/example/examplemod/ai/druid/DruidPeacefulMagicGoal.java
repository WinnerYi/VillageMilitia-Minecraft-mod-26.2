package com.example.examplemod.ai.druid;

import com.example.examplemod.entity.VillageDruidEntity;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

public class DruidPeacefulMagicGoal extends Goal {
    private static final int CAST_DURATION = 22;
    private static final int APPROACH_TIMEOUT = 80;
    private static final int MAX_FLOWERS_NEARBY = 5;
    private static final Block[] BLOOM_FLOWERS = {
        Blocks.DANDELION,
        Blocks.POPPY,
        Blocks.CORNFLOWER,
        Blocks.AZURE_BLUET,
        Blocks.OXEYE_DAISY,
        Blocks.ALLIUM
    };
    private static final ParticleOptions NATURE_LEAVES = ColorParticleOption.create(
        ParticleTypes.TINTED_LEAVES,
        0.30F,
        0.75F,
        0.25F
    );

    private enum PeacefulAction {
        CROP_BLESSING,
        BLOOM_FLORA
    }

    private final VillageDruidEntity druid;
    private int cooldownTicks = 80;
    private int approachTicks;
    private int castTicks;
    private boolean castingPhase;
    private BlockPos targetPos;
    private PeacefulAction action;

    public DruidPeacefulMagicGoal(VillageDruidEntity druid) {
        this.druid = druid;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.druid.getTarget() != null && this.druid.getTarget().isAlive()) {
            return false;
        }
        if (this.druid.isCasting() || this.druid.isBellRallied() || this.druid.isCelebrating()) {
            return false;
        }
        VillageDruidEntity.DruidMode mode = this.druid.getDruidMode();
        if (mode == VillageDruidEntity.DruidMode.FOLLOW || mode == VillageDruidEntity.DruidMode.GUARD) {
            return false;
        }
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }

        BlockPos cropPos = this.findNearbyGrowableCrop();
        if (cropPos != null) {
            this.targetPos = cropPos;
            this.action = PeacefulAction.CROP_BLESSING;
            return true;
        }

        if (this.druid.getRandom().nextFloat() < 0.45F) {
            BlockPos bloomPos = this.findNearbyBloomSpot();
            if (bloomPos != null) {
                this.targetPos = bloomPos;
                this.action = PeacefulAction.BLOOM_FLORA;
                return true;
            }
        }

        this.cooldownTicks = 60;
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.targetPos == null || this.action == null) {
            return false;
        }
        if (this.druid.getTarget() != null && this.druid.getTarget().isAlive()) {
            return false;
        }
        if (this.druid.isBellRallied() || this.druid.isCelebrating()) {
            return false;
        }
        VillageDruidEntity.DruidMode mode = this.druid.getDruidMode();
        if (mode == VillageDruidEntity.DruidMode.FOLLOW || mode == VillageDruidEntity.DruidMode.GUARD) {
            return false;
        }
        if (this.castingPhase) {
            return this.castTicks < CAST_DURATION;
        }
        return this.approachTicks < APPROACH_TIMEOUT;
    }

    @Override
    public void start() {
        this.approachTicks = 0;
        this.castTicks = 0;
        this.castingPhase = false;
    }

    @Override
    public void stop() {
        this.druid.setCasting(false);
        this.druid.setSpellType(0);
        this.druid.getNavigation().stop();
        this.targetPos = null;
        this.action = null;
        this.castingPhase = false;
        this.castTicks = 0;
        this.approachTicks = 0;
        this.cooldownTicks = ThreadLocalRandom.current().nextInt(120, 220);
    }

    @Override
    public void tick() {
        if (this.targetPos == null || this.action == null) {
            return;
        }

        double cx = this.targetPos.getX() + 0.5D;
        double cy = this.targetPos.getY() + 0.5D;
        double cz = this.targetPos.getZ() + 0.5D;
        this.druid.getLookControl().setLookAt(cx, cy, cz, 30.0F, 30.0F);

        if (!this.castingPhase) {
            this.approachTicks++;
            double distSq = this.druid.distanceToSqr(cx, cy, cz);
            if (distSq <= 10.24D) { // within 3.2 blocks
                this.druid.getNavigation().stop();
                this.castingPhase = true;
                this.castTicks = 0;
                this.druid.setSpellType(4); // gentle healing/nature cast pose
                this.druid.setCasting(true);
            } else if (this.approachTicks % 10 == 1 || this.druid.getNavigation().isDone()) {
                this.druid.getNavigation().moveTo(cx, this.targetPos.getY(), cz, 0.55D);
            }
            return;
        }

        this.castTicks++;
        this.druid.setCastTicks(this.castTicks);

        if (this.druid.level() instanceof ServerLevel serverLevel) {
            double angle = this.castTicks * 0.45D;
            double radius = 0.65D;
            serverLevel.sendParticles(
                this.action == PeacefulAction.CROP_BLESSING ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.CHERRY_LEAVES,
                cx + Math.cos(angle) * radius,
                this.targetPos.getY() + 0.25D + (this.castTicks * 0.03D),
                cz + Math.sin(angle) * radius,
                2,
                0.08D,
                0.08D,
                0.08D,
                0.01D
            );
            if (this.castTicks % 3 == 0) {
                serverLevel.sendParticles(
                    NATURE_LEAVES,
                    this.druid.getX(),
                    this.druid.getEyeY(),
                    this.druid.getZ(),
                    2,
                    0.35D,
                    0.25D,
                    0.35D,
                    0.01D
                );
            }
        }

        if (this.castTicks >= CAST_DURATION) {
            this.performPeacefulMagic();
        }
    }

    private void performPeacefulMagic() {
        if (!(this.druid.level() instanceof ServerLevel serverLevel) || this.targetPos == null) {
            return;
        }

        if (this.action == PeacefulAction.CROP_BLESSING) {
            int radius = this.druid.isElder() ? 1 : 0;
            boolean grewAny = false;
            for (BlockPos pos : BlockPos.betweenClosed(
                this.targetPos.offset(-radius, 0, -radius),
                this.targetPos.offset(radius, 0, radius)
            )) {
                BlockState state = serverLevel.getBlockState(pos);
                Block block = state.getBlock();
                boolean isAllowedPlant = pos.equals(this.targetPos)
                    || block instanceof CropBlock
                    || block instanceof SweetBerryBushBlock
                    || block instanceof SaplingBlock
                    || block instanceof StemBlock;
                if (isAllowedPlant
                    && block instanceof BonemealableBlock bonemealable
                    && bonemealable.isValidBonemealTarget(serverLevel, pos, state, BonemealSource.MOB)) {
                    bonemealable.performBonemeal(serverLevel, this.druid.getRandom(), pos, state, BonemealSource.MOB);
                    serverLevel.sendParticles(
                        ParticleTypes.HAPPY_VILLAGER,
                        pos.getX() + 0.5D,
                        pos.getY() + 0.5D,
                        pos.getZ() + 0.5D,
                        this.druid.isElder() ? 10 : 14,
                        0.45D,
                        0.35D,
                        0.45D,
                        0.04D
                    );
                    grewAny = true;
                }
            }
            if (grewAny) {
                this.druid.playSound(SoundEvents.BONE_MEAL_USE, 0.75F, 1.05F);
                this.druid.recordSpellCast();
            }
            return;
        }

        if (this.action == PeacefulAction.BLOOM_FLORA) {
            BlockPos below = this.targetPos.below();
            if (serverLevel.isEmptyBlock(this.targetPos)
                && serverLevel.getBlockState(below).is(Blocks.GRASS_BLOCK)) {
                Block flower = BLOOM_FLOWERS[this.druid.getRandom().nextInt(BLOOM_FLOWERS.length)];
                BlockState flowerState = flower.defaultBlockState();
                if (flowerState.canSurvive(serverLevel, this.targetPos)) {
                    serverLevel.setBlock(this.targetPos, flowerState, Block.UPDATE_ALL);
                    this.druid.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 1.35F);
                    this.druid.recordSpellCast();
                    serverLevel.sendParticles(
                        ParticleTypes.CHERRY_LEAVES,
                        this.targetPos.getX() + 0.5D,
                        this.targetPos.getY() + 0.35D,
                        this.targetPos.getZ() + 0.5D,
                        10,
                        0.3D,
                        0.25D,
                        0.3D,
                        0.02D
                    );
                    serverLevel.sendParticles(
                        ParticleTypes.HAPPY_VILLAGER,
                        this.targetPos.getX() + 0.5D,
                        this.targetPos.getY() + 0.4D,
                        this.targetPos.getZ() + 0.5D,
                        6,
                        0.25D,
                        0.2D,
                        0.25D,
                        0.02D
                    );
                }
            }
        }
    }

    private BlockPos findNearbyGrowableCrop() {
        BlockPos origin = this.druid.blockPosition();
        List<BlockPos> candidates = new ArrayList<>();

        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-8, -2, -8), origin.offset(8, 2, 8))) {
            BlockState state = this.druid.level().getBlockState(pos);
            Block block = state.getBlock();
            if ((block instanceof CropBlock
                || block instanceof SweetBerryBushBlock
                || block instanceof SaplingBlock
                || block instanceof StemBlock)
                && block instanceof BonemealableBlock bonemealable
                && bonemealable.isValidBonemealTarget(this.druid.level(), pos, state, BonemealSource.MOB)) {
                candidates.add(pos.immutable());
            }
        }

        if (candidates.isEmpty()) {
            return null;
        }
        return candidates.get(this.druid.getRandom().nextInt(candidates.size()));
    }

    private BlockPos findNearbyBloomSpot() {
        BlockPos origin = this.druid.blockPosition();
        int nearbyFlowers = 0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, -2, -5), origin.offset(5, 2, 5))) {
            if (this.druid.level().getBlockState(pos).is(BlockTags.FLOWERS)) {
                nearbyFlowers++;
                if (nearbyFlowers >= MAX_FLOWERS_NEARBY) {
                    return null;
                }
            }
        }

        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -1, -6), origin.offset(6, 1, 6))) {
            if (this.druid.level().isEmptyBlock(pos)
                && this.druid.level().getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
                spots.add(pos.immutable());
            }
        }

        if (spots.isEmpty()) {
            return null;
        }
        return spots.get(this.druid.getRandom().nextInt(spots.size()));
    }
}
