// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.upgrades;

import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.turtle.TurtleCommandResult;
import dan200.computercraft.api.turtle.TurtleUseOptions;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.api.upgrades.MutableUpgradeHandle;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import dan200.computercraft.shared.turtle.core.PendingTridentFlight;
import dan200.computercraft.shared.turtle.core.TurtleBrain;
import dan200.computercraft.shared.ModRegistry;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class TurtleTrident {
    private TurtleTrident() {
    }

    static TurtleTool.Action throwTrident(
        ITurtleAccess turtle,
        TurtleSide side,
        MutableUpgradeHandle<ITurtleUpgrade> handle,
        ItemStackTemplate original,
        ServerPlayer player,
        TridentItem trident,
        TurtleUseOptions options
    ) {
        var level = (ServerLevel) turtle.getLevel();
        var stack = player.getMainHandItem();

        if (hasEnchantment(level, stack, Enchantments.RIPTIDE)) {
            return TurtleTool.Action.failure("Riptide tridents cannot be thrown");
        }
        var loyalty = hasEnchantment(level, stack, Enchantments.LOYALTY);
        if (options.power().isPresent()) {
            return TurtleTool.Action.failure("Tridents do not support power");
        }

        options.elevation().ifPresent(angle -> player.setXRot(-angle.floatValue()));

        var existing = new HashSet<UUID>();
        for (var entity : level.getAllEntities()) {
            if (entity instanceof ThrownTrident thrown) existing.add(thrown.getUUID());
        }

        List<ThrownTrident> spawned = List.of();
        try {
            var use = player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
            if (!use.consumesAction() || !player.isUsingItem()) {
                restore(player, original);
                return TurtleTool.Action.failure("Cannot start trident throw");
            }

            var remaining = stack.getUseDuration(player) - TridentItem.THROW_THRESHOLD_TIME;
            var released = trident.releaseUsing(stack, level, player, remaining);
            spawned = newlySpawned(level, existing);
            if (!released || spawned.size() != 1) {
                discard(spawned);
                restore(player, original);
                return TurtleTool.Action.failure("Cannot throw trident");
            }

            // The projectile now owns the only physical trident. Do not let the generic
            // write-back path restore the mutated hand stack to the turtle.
            if (loyalty) {
                var flight = UUID.randomUUID();
                var owner = (TurtleBrain) turtle;
                var marker = new TridentOwnership(owner.getTurtleUuid(), flight, side.ordinal());
                var pickup = spawned.get(0).getPickupItemStackOrigin();
                pickup.set(ModRegistry.DataComponents.TRIDENT_OWNERSHIP.get(), marker);
                owner.addTridentFlight(new PendingTridentFlight(flight, spawned.get(0).getUUID(), marker.side(), PendingTridentFlight.State.OUT));
            }
            handle.remove();
            return TurtleTool.Action.transferred();
        } catch (RuntimeException e) {
            spawned = newlySpawned(level, existing);
            discard(spawned);
            restore(player, original);
            return TurtleTool.Action.failure("Cannot throw trident");
        }
    }

    private static boolean hasEnchantment(ServerLevel level, ItemStack stack, ResourceKey<Enchantment> key) {
        var enchantment = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        return EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack) > 0;
    }

    private static List<ThrownTrident> newlySpawned(ServerLevel level, Set<UUID> existing) {
        var spawned = new ArrayList<ThrownTrident>();
        for (var entity : level.getAllEntities()) {
            if (entity instanceof ThrownTrident thrown && !existing.contains(thrown.getUUID())) spawned.add(thrown);
        }
        return spawned;
    }

    private static void discard(List<ThrownTrident> spawned) {
        for (var thrown : spawned) thrown.discard();
    }

    private static void restore(ServerPlayer player, ItemStackTemplate original) {
        player.setItemInHand(InteractionHand.MAIN_HAND, original.create());
    }
}
