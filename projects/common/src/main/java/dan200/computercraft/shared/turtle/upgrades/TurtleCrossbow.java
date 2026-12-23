// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.upgrades;

import dan200.computercraft.api.turtle.TurtleCommandResult;
import dan200.computercraft.api.turtle.TurtleUseOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;

final class TurtleCrossbow {
    private TurtleCrossbow() {
    }

    static TurtleCommandResult load(ServerPlayer player, CrossbowItem crossbow) {
        if (!crossbow.getSupportedHeldProjectiles().test(player.getOffhandItem())) {
            return TurtleCommandResult.failure("No arrows or firework rockets in selected slot");
        }

        var stack = player.getMainHandItem();
        var level = player.level();
        var result = player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
        if (!result.consumesAction() || !player.isUsingItem()) return TurtleCommandResult.failure("Cannot load crossbow");

        // In 26.4.1 the fully charged use tick consumes ammo and sets CHARGED_PROJECTILES.
        var remaining = stack.getUseDuration(player) - CrossbowItem.getChargeDuration(stack, player);
        crossbow.onUseTick(level, player, stack, remaining);
        return CrossbowItem.isCharged(stack)
            ? TurtleCommandResult.success() : TurtleCommandResult.failure("Cannot load crossbow");
    }

    static TurtleCommandResult shoot(ServerPlayer player, TurtleUseOptions options) {
        options.elevation().ifPresent(angle -> player.setXRot(-angle.floatValue()));
        var stack = player.getMainHandItem();
        var result = player.gameMode.useItem(player, player.level(), stack, InteractionHand.MAIN_HAND);
        return result.consumesAction() && !CrossbowItem.isCharged(stack)
            ? TurtleCommandResult.success() : TurtleCommandResult.failure("Cannot fire crossbow");
    }
}
