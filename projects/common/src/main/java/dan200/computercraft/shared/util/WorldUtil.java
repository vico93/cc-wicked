// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.shared.util;

import dan200.computercraft.core.util.Nullability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.SectionPos;
import net.minecraft.core.dispenser.DropItemDispenseBehavior;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class WorldUtil {
    @SuppressWarnings("deprecation")
    public static boolean isLiquidBlock(Level world, BlockPos pos) {
        return world.isInWorldBounds(pos) && world.getBlockState(pos).liquid();
    }

    @SuppressWarnings("deprecation")
    public static boolean isEmptyBlock(BlockState state) {
        return state.isAir() || state.liquid();
    }

    public static boolean isVecInside(VoxelShape shape, Vec3 vec) {
        if (shape.isEmpty()) return false;
        // AxisAlignedBB.contains, but without strict inequalities.
        var bb = shape.bounds();
        return vec.x >= bb.minX && vec.x <= bb.maxX && vec.y >= bb.minY && vec.y <= bb.maxY && vec.z >= bb.minZ && vec.z <= bb.maxZ;
    }

    public static HitResult clip(Level world, Vec3 from, Vec3 direction, double distance, @Nullable Entity source) {
        var to = from.add(direction.x * distance, direction.y * distance, direction.z * distance);
        return clip(world, from, to, source);
    }

    public static HitResult clip(Level world, Vec3 from, Vec3 to, @Nullable Entity source) {
        return clip(world, world, from, to, source);
    }

    /**
     * Find the first visible entity without loading chunks. Block collision shapes and unloaded chunks stop the ray.
     *
     * @param world     The level to search on the server thread.
     * @param from      The start of the ray.
     * @param direction The unit direction of the ray.
     * @param range     The maximum distance to the hit, in blocks (inclusive).
     * @return The nearest entity hit, or {@code null} if there is none in range.
     */
    public static @Nullable EntityHitResult clipEntityInLoadedChunks(Level world, Vec3 from, Vec3 direction, double range) {
        // AABB.clip excludes the endpoint. Trace just past it, then enforce the original range on the hit.
        var to = from.add(direction.scale(range + 1.0e-6));
        var hit = clip(world, new LoadedBlocks(world), from, to, null);
        return hit instanceof EntityHitResult entityHit && from.distanceToSqr(hit.getLocation()) <= range * range
            ? entityHit : null;
    }

    private static HitResult clip(Level world, BlockGetter blocks, Vec3 from, Vec3 to, @Nullable Entity source) {
        var context = source == null
            ? new ContextlessClipContext(world, from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE)
            : new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source);

        var blockHit = blocks.clip(context);
        var distance = blockHit.getType() == HitResult.Type.MISS
            ? from.distanceToSqr(to) : blockHit.getLocation().distanceToSqr(from);
        var entityHit = getEntityHitResult(world, from, to, new AABB(from, to).inflate(1), distance, source);

        return entityHit == null ? blockHit : entityHit;
    }

    /**
     * Treat missing chunks as solid, including when a block's collision shape queries its neighbours.
     *
     * @param level The level whose loaded chunks are visible to the ray.
     */
    private record LoadedBlocks(Level level) implements BlockGetter {
        private @Nullable LevelChunk getChunk(BlockPos pos) {
            var x = SectionPos.blockToSectionCoord(pos.getX());
            var z = SectionPos.blockToSectionCoord(pos.getZ());
            return level.getChunkSource().getChunkNow(x, z);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            var chunk = getChunk(pos);
            return chunk == null ? Blocks.BARRIER.defaultBlockState() : chunk.getBlockState(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            var chunk = getChunk(pos);
            return chunk == null ? null : chunk.getBlockEntity(pos);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinY() {
            return level.getMinY();
        }
    }

    /**
     * Perform a ray trace to the nearest entity. Derived from the various methods in {@link ProjectileUtil}.
     *
     * @param level      The current level.
     * @param from       The start point of the ray trace.
     * @param to         The end point of the ray trace.
     * @param bounds     The range the entities should be within.
     * @param distanceSq The maximum distance an entity can be away from the start vector.
     * @param source     An optional entity to ignore, which typically will be the entity performing the ray trace.
     * @return The found entity, or {@code null}.
     */
    private static @Nullable EntityHitResult getEntityHitResult(
        Level level, Vec3 from, Vec3 to, AABB bounds, double distanceSq, @Nullable Entity source
    ) {
        // If the distance is empty, we'll never collide anyway!
        if (distanceSq <= 0) return null;

        var bestDistance = distanceSq;
        Entity bestEntity = null;
        Vec3 bestHit = null;

        for (var entity : level.getEntities(source, bounds, WorldUtil::canCollide)) {
            var aabb = entity.getBoundingBox().inflate(entity.getPickRadius());

            // clip doesn't work when inside the entity. Just assume we've got a perfect match and break.
            if (aabb.contains(from)) {
                bestHit = from;
                bestEntity = entity;
                break;
            }

            var clip = aabb.clip(from, to);
            if (clip.isEmpty()) continue;

            var hit = clip.get();
            var newDistance = from.distanceToSqr(hit);
            if (newDistance < bestDistance) {
                bestEntity = entity;
                bestHit = hit;
                bestDistance = newDistance;
            }
        }

        return bestEntity == null ? null : new EntityHitResult(bestEntity, Nullability.assertNonNull(bestHit));
    }

    private static boolean canCollide(Entity entity) {
        return entity != null && entity.isAlive() && entity.isPickable();
    }

    public static Vec3 getRayStart(Player entity) {
        return entity.getEyePosition();
    }

    public static Vec3 getRayEnd(Player player) {
        return getRayStart(player).add(player.getLookAngle().scale(player.blockInteractionRange()));
    }

    private static final double DROP_SPEED = 0.0172275 * 6;

    /**
     * Drop an item stack into the world from a block.
     * <p>
     * This behaves similarly to {@link DropItemDispenseBehavior#spawnItem(Level, ItemStack, int, Direction, Position)},
     * though supports a {@code null} direction (in which case the item will have no velocity) and produces a slightly
     * different arc.
     *
     * @param level     The level to drop the item in.
     * @param pos       The position to drop the stack from.
     * @param direction The direction to drop in, or {@code null}.
     * @param stack     The stack to drop.
     */
    public static void dropItemStack(Level level, BlockPos pos, @Nullable Direction direction, ItemStack stack) {
        double xDir;
        double yDir;
        double zDir;
        if (direction != null) {
            xDir = direction.getStepX();
            yDir = direction.getStepY();
            zDir = direction.getStepZ();
        } else {
            xDir = 0.0;
            yDir = 0.0;
            zDir = 0.0;
        }

        var xPos = pos.getX() + 0.5 + xDir * 0.7;
        var yPos = pos.getY() + 0.5 + yDir * 0.7;
        var zPos = pos.getZ() + 0.5 + zDir * 0.7;

        var item = new ItemEntity(level, xPos, yPos, zPos, stack.copy());
        var baseSpeed = level.getRandom().nextDouble() * 0.1 + 0.2;
        item.setDeltaMovement(
            level.getRandom().triangle(xDir * baseSpeed, DROP_SPEED),
            // Vanilla ignores the yDir and does a constant 0.2, but that gives the item a higher arc than we want.
            level.getRandom().triangle(yDir * baseSpeed, DROP_SPEED),
            level.getRandom().triangle(zDir * baseSpeed, DROP_SPEED)
        );
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    /**
     * A custom {@link ClipContext} which allows an empty entity.
     * <p>
     * This isn't needed on Forge, but is useful on Fabric.
     */
    private static class ContextlessClipContext extends ClipContext {
        private final Block block;

        ContextlessClipContext(Level level, Vec3 from, Vec3 to, Block block, Fluid fluid) {
            super(from, to, block, fluid, new ItemEntity(EntityTypes.ITEM, level));
            this.block = block;
        }

        @Override
        public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
            return block.get(state, level, pos, CollisionContext.empty());
        }
    }
}
