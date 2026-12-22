// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlock;
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import dan200.computercraft.shared.config.Config;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tracks the block computers and robots which are currently loaded, and maintains one forced-chunk ticket for each
 * chunk containing at least one enabled device.
 */
public final class ChunkLoadingManager {
    private final MinecraftServer server;
    private final Map<ChunkReference, DeviceCounts> counts = new HashMap<>();
    private final IdentityHashMap<AbstractComputerBlockEntity, Registration> registrations = new IdentityHashMap<>();
    private final Set<ChunkReference> toReassert = new HashSet<>();
    private boolean started;

    public ChunkLoadingManager(MinecraftServer server) {
        this.server = server;
    }

    /**
     * Register a block entity once it is active in a server chunk.
     *
     * @param owner The ticking computer or turtle, including devices which are powered off.
     */
    public void register(AbstractComputerBlockEntity owner) {
        var registration = track(owner);
        if (registration != null) reconcile(registration.level, registration.chunkPosition);
    }

    private @Nullable Registration track(AbstractComputerBlockEntity owner) {
        // A block entity has a fixed position. Moving a turtle creates a new block entity.
        if (registrations.containsKey(owner) || owner.isRemoved()) return null;
        var kind = owner.getChunkLoadingKind();
        if (kind == null || !(owner.getLevel() instanceof ServerLevel level)) return null;

        var registration = new Registration(level, ChunkPos.pack(owner.getBlockPos()), kind);
        registrations.put(owner, registration);
        adjust(registration, 1);
        return registration;
    }

    /**
     * Remove a block entity after an actual removal from the world.
     *
     * @param owner The removed block entity.
     */
    public void unregister(AbstractComputerBlockEntity owner) {
        var registration = registrations.remove(owner);
        if (registration == null) return;

        adjust(registration, -1);
        reconcile(registration.level, registration.chunkPosition);
    }

    /**
     * Transfer a registered turtle to its new block entity after its state has been copied successfully.
     *
     * @param oldOwner The turtle at the source position.
     * @param newOwner The turtle now holding the live brain.
     */
    public void transfer(AbstractComputerBlockEntity oldOwner, AbstractComputerBlockEntity newOwner) {
        if (!registrations.containsKey(oldOwner)) return;
        // Count the destination first so a move within a chunk never drops its ticket.
        register(newOwner);
        unregister(oldOwner);
    }

    /**
     * Reconcile an owned chunk when it becomes available, removing stale tickets without scanning other chunks.
     *
     * @param chunk The full chunk after its block entities have loaded.
     */
    public void onChunkLoad(LevelChunk chunk) {
        if (!started || !anyEnabled() || !(chunk.getLevel() instanceof ServerLevel level)) return;

        var packed = chunk.getPos().pack();
        if (!level.getForceLoadedChunks().contains(packed)) return;
        var saved = level.getDataStorage().get(OwnedChunks.TYPE);
        if (saved != null && saved.contains(packed)) reconcileOwnedChunk(level, chunk);
    }

    /**
     * Forget live block-entity references after a chunk fully unloads.
     *
     * @param chunk The unloading chunk, before vanilla clears its block entities.
     */
    public void onChunkUnload(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ServerLevel level)) return;

        // Both loaders notify us before setRemoved(). Forget the live owners without releasing saved tickets on shutdown.
        var reference = new ChunkReference(level.dimension(), chunk.getPos().pack());
        if (counts.remove(reference) == null) return;
        toReassert.remove(reference);
        for (var entity : chunk.getBlockEntities().values()) {
            if (entity instanceof AbstractComputerBlockEntity computer) registrations.remove(computer);
        }
    }

    /**
     * Reassert the feature's ticket if another source removes a vanilla forced ticket while an enabled device still
     * occupies the chunk.
     *
     * @param level  The level whose tickets changed.
     * @param packed The packed chunk position.
     */
    public void onChunkTicketLevelChanged(ServerLevel level, long packed) {
        // Ticket updates can precede block entity loading. They never prove a saved chunk is empty. Also avoid
        // synchronously requesting a chunk from inside the distance manager, or reactivating tickets at shutdown.
        if (!started || !anyEnabled() || counts.isEmpty() || level.getForceLoadedChunks().contains(packed)) return;
        var reference = new ChunkReference(level.dimension(), packed);
        if (shouldForce(reference)) toReassert.add(reference);
    }

    void tick() {
        if (toReassert.isEmpty()) return;
        var pending = List.copyOf(toReassert);
        toReassert.clear();
        for (var reference : pending) {
            var level = server.getLevel(reference.dimension);
            if (level != null && shouldForce(reference)) reconcile(level, reference.chunkPosition);
        }
    }

    /**
     * Reconcile active devices and persisted CC-owned tickets after a server config reload.
     */
    void reconcileConfig() {
        if (!started || server.isStopped()) return;
        if (!anyEnabled()) {
            for (var level : server.getAllLevels()) {
                var saved = level.getDataStorage().get(OwnedChunks.TYPE);
                if (saved != null) releaseAll(level, saved);
            }
            return;
        }

        for (var reference : List.copyOf(counts.keySet())) {
            var level = server.getLevel(reference.dimension);
            if (level != null) reconcile(level, reference.chunkPosition);
        }
    }

    /**
     * Reconcile persisted tickets once the server has loaded its levels.
     */
    public void reconcileStartup() {
        started = true;
        for (var level : server.getAllLevels()) {
            var saved = level.getDataStorage().get(OwnedChunks.TYPE);
            if (saved == null) continue;

            if (!anyEnabled()) {
                releaseAll(level, saved);
                continue;
            }

            for (var packed : List.copyOf(saved.chunks)) {
                // Vanilla has activated its saved tickets. Do not load missing chunks to recover orphaned metadata.
                if (!level.getForceLoadedChunks().contains(packed)) {
                    saved.remove(packed);
                    continue;
                }

                // If the full chunk isn't available yet, onChunkLoad will validate it when it arrives.
                var chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(packed), ChunkPos.getZ(packed));
                if (chunk != null) reconcileOwnedChunk(level, chunk);
            }
        }
    }

    private void reconcileOwnedChunk(ServerLevel level, LevelChunk chunk) {
        // Include packed block entities. Rebuild both counts before deciding whether a shared ticket is still needed.
        for (var pos : chunk.getBlockEntitiesPos()) {
            if (chunk.getBlockState(pos).getBlock() instanceof AbstractComputerBlock<?>
                && chunk.getBlockEntity(pos) instanceof AbstractComputerBlockEntity computer) {
                track(computer);
            }
        }
        reconcile(level, chunk.getPos().pack());
    }

    private void adjust(Registration registration, int delta) {
        var reference = new ChunkReference(registration.level.dimension(), registration.chunkPosition);
        var chunkCounts = counts.computeIfAbsent(reference, ignored -> new DeviceCounts());
        if (registration.kind == DeviceKind.COMPUTER) {
            chunkCounts.computers += delta;
        } else {
            chunkCounts.robots += delta;
        }

        if (chunkCounts.computers < 0 || chunkCounts.robots < 0) {
            throw new IllegalStateException("Negative chunk-loading device count at " + reference);
        }
        if (chunkCounts.isEmpty()) counts.remove(reference);
    }

    private boolean shouldForce(ChunkReference reference) {
        var chunkCounts = counts.get(reference);
        if (chunkCounts == null) return false;
        return (Config.enableComputerChunkLoading && chunkCounts.computers > 0)
            || (Config.enableTurtleChunkLoading && chunkCounts.robots > 0);
    }

    private void reconcile(ServerLevel level, long packed) {
        if (shouldForce(new ChunkReference(level.dimension(), packed))) {
            // Vanilla has no owner field. Never claim an existing /forceload ticket.
            if (level.getForceLoadedChunks().contains(packed)) return;
            var saved = level.getDataStorage().computeIfAbsent(OwnedChunks.TYPE);
            saved.add(packed);
            var pos = ChunkPos.unpack(packed);
            if (!level.setChunkForced(pos.x(), pos.z(), true) && !level.getForceLoadedChunks().contains(packed)) {
                saved.remove(packed);
            }
        } else {
            var saved = level.getDataStorage().get(OwnedChunks.TYPE);
            if (saved == null || !saved.contains(packed)) return;
            var pos = ChunkPos.unpack(packed);
            level.setChunkForced(pos.x(), pos.z(), false);
            saved.remove(packed);
        }
    }

    private void releaseAll(ServerLevel level, OwnedChunks saved) {
        for (var packed : List.copyOf(saved.chunks)) {
            var pos = ChunkPos.unpack(packed);
            level.setChunkForced(pos.x(), pos.z(), false);
            saved.remove(packed);
        }
    }

    private boolean anyEnabled() {
        return Config.enableComputerChunkLoading || Config.enableTurtleChunkLoading;
    }

    public enum DeviceKind {
        COMPUTER,
        ROBOT,
    }

    private record ChunkReference(ResourceKey<Level> dimension, long chunkPosition) {
    }

    private record Registration(ServerLevel level, long chunkPosition, DeviceKind kind) {
    }

    private static final class DeviceCounts {
        private int computers;
        private int robots;

        boolean isEmpty() {
            return computers == 0 && robots == 0;
        }
    }

    private static final class OwnedChunks extends SavedData {
        private static final Codec<OwnedChunks> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.listOf().fieldOf("chunks").forGetter(data -> List.copyOf(data.chunks))
        ).apply(instance, OwnedChunks::new));

        private static final SavedDataType<OwnedChunks> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "chunk_loading"),
            OwnedChunks::new,
            CODEC,
            DataFixTypes.LEVEL
        );

        private final Set<Long> chunks;

        private OwnedChunks() {
            this(List.of());
        }

        private OwnedChunks(List<Long> chunks) {
            this.chunks = new HashSet<>(chunks);
        }

        private boolean contains(long chunk) {
            return chunks.contains(chunk);
        }

        private void add(long chunk) {
            if (chunks.add(chunk)) setDirty();
        }

        private void remove(long chunk) {
            if (chunks.remove(chunk)) setDirty();
        }
    }
}
