// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.upgrades;

import dan200.computercraft.api.turtle.TurtleCommandResult;
import dan200.computercraft.api.turtle.TurtleUseOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BowItem;

final class TurtleBow {
    private TurtleBow() {
    }

    static TurtleCommandResult shoot(ServerPlayer player, BowItem bow, TurtleUseOptions options) {
        if (!bow.getSupportedHeldProjectiles().test(player.getOffhandItem())) {
            return TurtleCommandResult.failure("No arrows in selected slot");
        }

        // TurtlePlayer has already set the yaw and vertical aim. Minecraft pitch increases downwards.
        options.elevation().ifPresent(angle -> player.setXRot(-angle.floatValue()));
        var stack = player.getMainHandItem();
        var level = player.level();
        var result = player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
        if (!result.consumesAction() || !player.isUsingItem()) return TurtleCommandResult.failure("Cannot draw bow");

        // Simulate the draw in this action. BowItem returns whether the shot was released, even for Infinity.
        var remaining = stack.getUseDuration(player) - drawDuration(options.power().orElse(1.0));
        return bow.releaseUsing(stack, level, player, remaining)
            ? TurtleCommandResult.success() : TurtleCommandResult.failure("Cannot fire bow");
    }

    private static int drawDuration(double power) {
        var best = BowItem.MAX_DRAW_DURATION;
        var error = Double.POSITIVE_INFINITY;
        for (var ticks = 1; ticks <= BowItem.MAX_DRAW_DURATION; ticks++) {
            var strength = BowItem.getPowerForTime(ticks);
            if (strength < 0.1) continue; // Vanilla discards weaker shots.
            var difference = Math.abs(power - strength);
            if (difference < error) {
                best = ticks;
                error = difference;
            }
        }
        return best;
    }
}
