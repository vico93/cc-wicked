// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.core;

import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleAnimation;
import dan200.computercraft.api.turtle.TurtleCommand;
import dan200.computercraft.api.turtle.TurtleCommandResult;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.turtle.TurtleUtil;
import dan200.computercraft.shared.util.DropConsumer;
import dan200.computercraft.shared.util.WorldUtil;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.phys.EntityHitResult;

/** A turtle right-clicking a block or entity with an item. */
public final class TurtleUseCommand implements TurtleCommand {
    private final InteractDirection direction;

    public TurtleUseCommand(InteractDirection direction) {
        this.direction = direction;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        if (turtle.getInventory().getItem(turtle.getSelectedSlot()).isEmpty()) {
            return TurtleCommandResult.failure("No items to use");
        }

        var direction = this.direction.toWorldDir(turtle);
        var player = TurtlePlayer.get(turtle);
        player.loadInventory(turtle);

        var result = useInventory(turtle, player, direction);
        player.unloadInventory(turtle);
        if (result.isSuccess()) turtle.playAnimation(TurtleAnimation.WAIT);
        return result;
    }

    /**
     * Use the item currently held by a prepared turtle player.
     *
     * @param turtle       The turtle performing the interaction.
     * @param turtlePlayer The fake player holding the item.
     * @param direction    The direction the turtle is interacting in.
     * @return Whether an item or block interaction occurred.
     */
    public static TurtleCommandResult use(ITurtleAccess turtle, TurtlePlayer turtlePlayer, Direction direction) {
        return use(turtle, turtlePlayer, direction, false);
    }

    /**
     * Use the item currently held by a turtle player with the turtle's inventory loaded.
     *
     * @param turtle       The turtle performing the interaction.
     * @param turtlePlayer The fake player holding the item and turtle inventory.
     * @param direction    The direction the turtle is interacting in.
     * @return Whether an item or block interaction occurred.
     */
    public static TurtleCommandResult useInventory(ITurtleAccess turtle, TurtlePlayer turtlePlayer, Direction direction) {
        return use(turtle, turtlePlayer, direction, true);
    }

    private static TurtleCommandResult use(ITurtleAccess turtle, TurtlePlayer turtlePlayer, Direction direction, boolean inventoryLoaded) {
        var level = (ServerLevel) turtle.getLevel();
        turtlePlayer.setPosition(turtle, turtle.getPosition(), direction);

        var player = turtlePlayer.player();
        var stack = player.getItemInHand(InteractionHand.MAIN_HAND);

        // Interact with an entity in the turtle's reach first, just as a player does.
        var hit = WorldUtil.clip(level, player.position(), player.getViewVector(1.0f), 1.5, null);
        if (hit instanceof EntityHitResult entityHit) {
            DropConsumer.set(entityHit.getEntity());
            var interacted = PlatformHelper.get().interactWithEntity(player, entityHit);
            if (inventoryLoaded) {
                TurtleUtil.stopConsumingPlayer(turtle, turtlePlayer);
            } else {
                TurtleUtil.stopConsuming(turtle);
            }
            if (interacted) return TurtleCommandResult.success();
        }

        var blockPosition = turtle.getPosition().relative(direction);
        // Hoeing and path-making can target the block below a turtle with a gap beneath it.
        if (direction == Direction.DOWN && level.isEmptyBlock(blockPosition)) blockPosition = blockPosition.below();

        if (level.isInWorldBounds(blockPosition) && !level.isEmptyBlock(blockPosition)) {
            if (level.getBlockState(blockPosition).getBlock() instanceof GameMasterBlock) {
                return TurtleCommandResult.failure("Cannot use item on protected block");
            }
            if (turtlePlayer.isBlockProtected(level, blockPosition)) {
                return TurtleCommandResult.failure("Cannot use item in protected area");
            }

            var blockHit = TurtlePlaceCommand.getHitResult(blockPosition, direction.getOpposite());
            var useOn = PlatformHelper.get().useOn(player, stack, blockHit);
            switch (useOn) {
                case PlatformHelper.UseOnResult.Handled handled -> {
                    if (handled.result().consumesAction()) return TurtleCommandResult.success();
                    return TurtleCommandResult.failure("Cannot use item here");
                }
                case PlatformHelper.UseOnResult.Continue canUse -> {
                    if (canUse.block()) {
                        var block = level.getBlockState(blockPosition);
                        var blockResult = block.useItemOn(stack, level, player, InteractionHand.MAIN_HAND, blockHit);
                        if (blockResult.consumesAction()) return TurtleCommandResult.success();

                        if (blockResult instanceof InteractionResult.TryEmptyHandInteraction &&
                            block.is(dan200.computercraft.api.ComputerCraftTags.Blocks.TURTLE_CAN_USE) &&
                            block.useWithoutItem(level, player, blockHit).consumesAction()
                        ) {
                            return TurtleCommandResult.success();
                        }
                    }

                    if (canUse.item() && stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, blockHit)).consumesAction()) {
                        return TurtleCommandResult.success();
                    }
                }
            }
        }

        // Some items, such as buckets and projectiles, implement their right-click action through Item#use.
        return player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND).consumesAction()
            ? TurtleCommandResult.success() : TurtleCommandResult.failure("Cannot use item here");
    }
}
