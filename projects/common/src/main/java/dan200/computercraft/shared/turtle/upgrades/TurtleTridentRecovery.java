// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.upgrades;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity;
import dan200.computercraft.shared.turtle.core.PendingTridentFlight;
import dan200.computercraft.shared.turtle.core.TurtleBrain;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import dan200.computercraft.impl.TurtleUpgrades;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side Loyalty recovery. The projectile remains the sole owner of the item. */
public final class TurtleTridentRecovery {
    private static final Map<UUID, TurtleBlockEntity> TURTLES = new HashMap<>();

    private TurtleTridentRecovery() {}

    public static void register(TurtleBlockEntity turtle) {
        if (!turtle.getLevel().isClientSide()) {
            var id = ((TurtleBrain) turtle.getAccess()).getTurtleUuid();
            TURTLES.put(id, turtle);
        }
    }

    public static void onRemoved(TurtleBlockEntity turtle) {
        var id = ((TurtleBrain) turtle.getAccess()).getTurtleUuid();
        TURTLES.remove(id);
        var server = turtle.getLevel().getServer();
        if (server == null) return;
        var tombstones = OrphanTombstones.get(server);
        for (var flight : ((TurtleBrain) turtle.getAccess()).getTridentFlights()) tombstones.add(flight.projectile());
    }

    public static void tick(MinecraftServer server) {
        for (var level : server.getAllLevels()) {
            for (var entity : level.getAllEntities()) {
                if (!(entity instanceof ThrownTrident trident)) continue;
                var marker = TridentOwnership.get(trident.getPickupItemStackOrigin());
                if (marker == null) continue;
                var tombstones = OrphanTombstones.get(server);
                if (tombstones.contains(trident.getUUID())) {
                    dropOrphan(trident);
                    tombstones.remove(trident.getUUID());
                    continue;
                }
                var turtle = TURTLES.get(marker.turtle());
                if (turtle == null || turtle.isRemoved()) {
                    continue;
                }
                // A saved turtle block entity may remain in the identity map for a short time after its chunk unloads.
                // Keep the flight metadata and marker intact until the turtle is genuinely available again.
                if (!turtle.getLevel().isLoaded(turtle.getBlockPos())) continue;
                var brain = (TurtleBrain) turtle.getAccess();
                var flight = brain.getTridentFlights().stream().filter(x -> x.flight().equals(marker.flight()) && x.projectile().equals(trident.getUUID())).findFirst().orElse(null);
                if (flight == null) continue;
                if (flight.state() == PendingTridentFlight.State.OUT) {
                    brain.updateTridentFlight(new PendingTridentFlight(flight.flight(), flight.projectile(), flight.side(), PendingTridentFlight.State.RETURNING));
                }
                var destination = originalSidePosition(turtle, marker.side());
                var delta = destination.subtract(trident.position());
                if (delta.lengthSqr() < 2.25) {
                    claim(trident, turtle, brain, flight);
                } else {
                    trident.setDeltaMovement(delta.normalize().scale(Math.min(1.8, Math.max(0.45, delta.length() * 0.25))));
                }
            }
        }
    }

    private static Vec3 originalSidePosition(TurtleBlockEntity turtle, int side) {
        var pos = turtle.getBlockPos();
        var direction = turtle.getDirection();
        var left = direction.getCounterClockWise();
        var offset = side == 0 ? left : left.getOpposite();
        return Vec3.atCenterOf(pos).add(offset.getStepX() * 0.45, 0.35, offset.getStepZ() * 0.45);
    }

    private static void claim(ThrownTrident trident, TurtleBlockEntity turtle, TurtleBrain brain, PendingTridentFlight flight) {
        var stack = trident.getPickupItemStackOrigin().copy();
        stack.remove(ModRegistry.DataComponents.TRIDENT_OWNERSHIP.get());
        trident.discard();
        var side = flight.side() == 0 ? dan200.computercraft.api.turtle.TurtleSide.LEFT : dan200.computercraft.api.turtle.TurtleSide.RIGHT;
        if (brain.getUpgrade(side) == null) {
            var upgrade = TurtleUpgrades.instance().get(turtle.getLevel().registryAccess(), stack);
            if (upgrade != null) brain.setUpgrade(side, upgrade);
            else if (!store(turtle, stack)) drop(turtle, stack);
        } else if (!store(turtle, stack)) {
            drop(turtle, stack);
        }
        brain.removeTridentFlight(flight.flight());
    }

    private static void drop(TurtleBlockEntity turtle, ItemStack stack) {
        turtle.getLevel().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(turtle.getLevel(), turtle.getBlockPos().getX() + .5, turtle.getBlockPos().getY() + .5, turtle.getBlockPos().getZ() + .5, stack));
    }

    private static void dropOrphan(ThrownTrident trident) {
        var stack = trident.getPickupItemStackOrigin().copy();
        stack.remove(ModRegistry.DataComponents.TRIDENT_OWNERSHIP.get());
        var level = trident.level();
        trident.discard();
        level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, trident.getX(), trident.getY(), trident.getZ(), stack));
    }

    private static boolean store(TurtleBlockEntity turtle, ItemStack stack) {
        var inventory = turtle.getAccess().getInventory();
        for (var i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).isEmpty()) {
                inventory.setItem(i, stack);
                inventory.setChanged();
                return true;
            }
        }
        return false;
    }

    public static boolean protectPickup(ItemStack stack) {
        return TridentOwnership.get(stack) != null;
    }

    private static final class OrphanTombstones extends SavedData {
        private static final Codec<OrphanTombstones> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().fieldOf("projectiles").forGetter(data -> data.projectiles.stream().map(UUID::toString).toList())
        ).apply(instance, OrphanTombstones::new));

        private static final SavedDataType<OrphanTombstones> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "turtle_trident_orphans"),
            OrphanTombstones::new, CODEC, DataFixTypes.LEVEL
        );

        private final java.util.Set<UUID> projectiles = new java.util.HashSet<>();

        private OrphanTombstones() {}

        private OrphanTombstones(java.util.List<String> projectiles) {
            for (var projectile : projectiles) {
                try { this.projectiles.add(UUID.fromString(projectile)); } catch (IllegalArgumentException ignored) { }
            }
        }

        private static OrphanTombstones get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        private boolean contains(UUID projectile) { return projectiles.contains(projectile); }

        private void add(UUID projectile) {
            if (projectiles.add(projectile)) setDirty();
        }

        private void remove(UUID projectile) {
            if (projectiles.remove(projectile)) setDirty();
        }
    }
}
