// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.shared.turtle.apis;

import dan200.computercraft.api.detail.VanillaDetailRegistries;
import dan200.computercraft.api.lua.*;
import dan200.computercraft.api.turtle.TurtleCommand;
import dan200.computercraft.api.turtle.TurtleCommandResult;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.api.turtle.TurtleUseOptions;
import dan200.computercraft.core.metrics.Metrics;
import dan200.computercraft.core.metrics.MetricsObserver;
import dan200.computercraft.shared.turtle.core.*;
import dan200.computercraft.shared.util.WorldUtil;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * Turtles are a robotic device, which can break and place blocks, attack mobs, and move about the world. They have
 * an internal inventory of 16 slots, allowing them to store blocks they have broken or would like to place.
 * <p>
 * ## Movement
 * Turtles are capable of moving through the world. As turtles are blocks themselves, they are confined to Minecraft's
 * grid, moving a single block at a time.
 * <p>
 * [`turtle.forward`] and [`turtle.back`] move the turtle in the direction it is facing, while [`turtle.up`] and
 * [`turtle.down`] move it up and down (as one might expect!). In order to move left or right, you first need
 * to turn the turtle using [`turtle.turnLeft`]/[`turtle.turnRight`] and then move forward or backwards.
 * <p>
 * > [!INFO]
 * > The name "turtle" comes from [Turtle graphics], which originated from the Logo programming language. Here you'd
 * > move a turtle with various commands like "move 10" and "turn left", much like ComputerCraft's turtles!
 * <p>
 * Moving a turtle (though not turning it) consumes *fuel*. If a turtle does not have any [fuel][`turtle.refuel`], it
 * won't move, and the movement functions will return [`false`]. If your turtle isn't going anywhere, the first thing to
 * check is if you've fuelled your turtle.
 * <p>
 * > [Handling errors][!TIP]
 * > Many turtle functions can fail in various ways. For instance, a turtle cannot move forward if there's already a
 * > block there. Instead of erroring, functions which can fail either return [`true`] if they succeed, or [`false`] and
 * > some error message if they fail.
 * >
 * > Unexpected failures can often lead to strange behaviour. It's often a good idea to check the return values of these
 * > functions, or wrap them in [`assert`] (for instance, use `assert(turtle.forward())` rather than `turtle.forward()`),
 * > so the program doesn't misbehave.
 * <p>
 * ## Detecting entities
 * Use [`turtle.detectEntity`], [`turtle.detectEntityUp`] or [`turtle.detectEntityDown`] to find the nearest entity
 * along the turtle's line of attack. No tool is required. The default range is 1.5 blocks, and you can look up to
 * 16 blocks away. Looking further does not extend the reach of [`turtle.attack`].
 * <p>
 * Detection and attack are separate commands. An entity can move between them, so checking for players or pets
 * before attacking cannot guarantee that they will be safe.
 * <p>
 * ## Turtle upgrades
 * Turtles have two upgrade slots, one on each side. Upgrades can be
 * equipped by crafting a turtle with the upgrade, or calling the [`turtle.equipLeft`]/[`turtle.equipRight`] functions.
 * <p>
 * Turtles can equip copper, iron, golden, diamond and netherite tools. More upgrades can be added with [datapacks].
 * For example, use a pickaxe to break blocks with [`turtle.dig`] or a sword to attack entities with [`turtle.attack`].
 * Use [`turtle.use`] to use an equipped tool or an item from the turtle's inventory on a block or entity.
 * <p>
 * Maces and spears only support [`turtle.attack`], [`turtle.attackUp`] and [`turtle.attackDown`]. Tridents also support
 * throwing with [`turtle.use`]. Their melee attacks use the normal turtle reach of 1.5 blocks from just inside the
 * attacking face.
 * A mace deals 6 base damage without a smash bonus. A melee trident deals 9. Throwing transfers a non-Loyalty trident
 * to its projectile; Loyalty returns to the turtle's original side when it is available.
 * Spears jab a single target without a charge bonus or the extended reach of a player's spear.
 * Base damage is 2 for copper, 3 for iron, 1 for gold, 4 for diamond and 5 for netherite.
 * <p>
 * Equip shears to shear sheep with [`turtle.use`] or harvest blocks such as leaves and wool with [`turtle.dig`].
 * Shears cannot attack. Like maces and tridents, they only lose durability when enchanted.
 * <p>
 * Iron, golden and diamond spears also lose durability only when enchanted. Copper spears lose one point per hit,
 * and turtles cannot equip enchanted copper spears. Netherite spears must be undamaged when equipped and never
 * wear out, even when enchanted.
 * <p>
 * Equip a bow and select a slot containing arrows to shoot with [`turtle.use`], [`turtle.useUp`] or
 * [`turtle.useDown`]. Only arrows in the selected slot are available.
 * Infinity still requires an arrow and saves ordinary arrows; tipped and spectral arrows are consumed.
 * Drawing and firing take one turtle action (8 ticks), faster than a player's 20-tick full draw.
 * <p>
 * An equipped crossbow takes two actions. The first loads an arrow (including tipped or spectral arrows) or
 * a firework rocket from the selected slot. The second fires the stored ammunition, even if you change slots.
 * A loaded crossbow stays loaded when unequipped. Check `charged` in [`turtle.getEquippedLeft`] or
 * [`turtle.getEquippedRight`] to see whether the next use will fire. Multishot and Piercing work as usual.
 * <p>
 * Bows and crossbows cannot dig or make melee attacks. They only lose durability when enchanted.
 * A successful shot can still miss. Loot from a ranged kill drops at the target and must be collected separately.
 * <p>
 * Some peripherals (namely [speakers][`speaker`] and Ender and Wireless [modems][`modem`]) can also be equipped as
 * upgrades. These are then accessible by accessing the `"left"` or `"right"` peripheral.
 * <p>
 * ## Recipes
 * <div class="recipe-container">
 *  <mc-recipe recipe="computercraft:turtle_normal"></mc-recipe>
 * </div>
 * <p>
 * [Turtle Graphics]: https://en.wikipedia.org/wiki/Turtle_graphics "Turtle graphics"
 * [datapacks]: https://datapacks.madefor.cc ""
 *
 * @cc.module turtle
 * @cc.since 1.3
 */
public class TurtleAPI implements ILuaAPI {
    private final MetricsObserver metrics;
    private final TurtleAccessInternal turtle;

    public TurtleAPI(MetricsObserver metrics, TurtleAccessInternal turtle) {
        this.metrics = metrics;
        this.turtle = turtle;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "turtle" };
    }

    private MethodResult trackCommand(TurtleCommand command) {
        metrics.observe(Metrics.TURTLE_OPS);
        return turtle.executeCommand(command);
    }

    /**
     * Move the turtle forward one block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether the turtle could successfully move.
     * @cc.treturn string|nil The reason the turtle could not move.
     */
    @LuaFunction
    public final MethodResult forward() {
        return trackCommand(new TurtleMoveCommand(MoveDirection.FORWARD));
    }

    /**
     * Move the turtle backwards one block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether the turtle could successfully move.
     * @cc.treturn string|nil The reason the turtle could not move.
     */
    @LuaFunction
    public final MethodResult back() {
        return trackCommand(new TurtleMoveCommand(MoveDirection.BACK));
    }

    /**
     * Move the turtle up one block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether the turtle could successfully move.
     * @cc.treturn string|nil The reason the turtle could not move.
     */
    @LuaFunction
    public final MethodResult up() {
        return trackCommand(new TurtleMoveCommand(MoveDirection.UP));
    }

    /**
     * Move the turtle down one block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether the turtle could successfully move.
     * @cc.treturn string|nil The reason the turtle could not move.
     */
    @LuaFunction
    public final MethodResult down() {
        return trackCommand(new TurtleMoveCommand(MoveDirection.DOWN));
    }

    /**
     * Rotate the turtle 90 degrees to the left.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether the turtle could successfully turn.
     * @cc.treturn string|nil The reason the turtle could not turn.
     */
    @LuaFunction
    public final MethodResult turnLeft() {
        return trackCommand(new TurtleTurnCommand(TurnDirection.LEFT));
    }

    /**
     * Rotate the turtle 90 degrees to the right.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether the turtle could successfully turn.
     * @cc.treturn string|nil The reason the turtle could not turn.
     */
    @LuaFunction
    public final MethodResult turnRight() {
        return trackCommand(new TurtleTurnCommand(TurnDirection.RIGHT));
    }

    /**
     * Attempt to break the block in front of the turtle. This only breaks blocks and never performs an item's use
     * action. Use {@link #use(IArguments)} to perform right-click interactions.
     * <p>
     * This requires a turtle tool capable of breaking the block. Diamond pickaxes (mining turtles) can break any
     * vanilla block breakable in survival mode. Shears can harvest blocks in Minecraft's three shears breaking-speed
     * tags, such as leaves, wool and vines. As with other digging tools, blocks with zero hardness and blocks in
     * `computercraft:turtle_always_breakable` are also allowed.
     *
     * @param side The specific tool to use. Should be "left" or "right".
     * @return The turtle command result.
     * @cc.treturn boolean Whether a block was broken.
     * @cc.treturn string|nil The reason no block was broken.
     * @cc.changed 1.6 Added optional side argument.
     */
    @LuaFunction
    public final MethodResult dig(Optional<TurtleSide> side) {
        metrics.observe(Metrics.TURTLE_OPS);
        return trackCommand(TurtleToolCommand.dig(InteractDirection.FORWARD, side.orElse(null)));
    }

    /**
     * Attempt to break the block above the turtle. See {@link #dig} for full details.
     *
     * @param side The specific tool to use.
     * @return The turtle command result.
     * @cc.treturn boolean Whether a block was broken.
     * @cc.treturn string|nil The reason no block was broken.
     * @cc.changed 1.6 Added optional side argument.
     */
    @LuaFunction
    public final MethodResult digUp(Optional<TurtleSide> side) {
        metrics.observe(Metrics.TURTLE_OPS);
        return trackCommand(TurtleToolCommand.dig(InteractDirection.UP, side.orElse(null)));
    }

    /**
     * Attempt to break the block below the turtle. See {@link #dig} for full details.
     *
     * @param side The specific tool to use.
     * @return The turtle command result.
     * @cc.treturn boolean Whether a block was broken.
     * @cc.treturn string|nil The reason no block was broken.
     * @cc.changed 1.6 Added optional side argument.
     */
    @LuaFunction
    public final MethodResult digDown(Optional<TurtleSide> side) {
        metrics.observe(Metrics.TURTLE_OPS);
        return trackCommand(TurtleToolCommand.dig(InteractDirection.DOWN, side.orElse(null)));
    }

    /**
     * Use an equipped tool or the selected inventory item in front of the turtle.
     * <p>
     * With no side, try equipped tools from left to right until one succeeds. Pass {@code "left"} or {@code "right"}
     * to select one tool, or {@code "inventory"} to use the selected slot. You can also pass a table with these
     * optional fields:
     * <p>
     * - `side`: the same choice as the string argument.
     * - `power`: bow shot strength from 0.1 to 1 (default 1), rounded to the nearest valid vanilla draw time.
     * - `elevation`: degrees from -90 to 90 (default 0). Positive angles aim up.
     * <p>
     * A tool which cannot aim will skip the action if either aiming option is supplied. Inventory use does not
     * support aiming. For an equipped bow, select arrows before shooting. Success means an arrow was fired.
     * <p>
     * With an empty crossbow, one call loads an arrow or firework rocket from the selected slot. With a loaded
      * crossbow, one call fires the stored ammunition. Aim with `elevation` on the firing call. Supplying `power`
       * prevents the crossbow from loading or firing. A trident can be thrown with `elevation`; Riptide tridents are
       * rejected. A successful throw transfers the trident to its projectile, and Loyalty returns it to the turtle.
       * Channeling
      * remains active through vanilla trident hit processing.
     * <p>
      * Equipped shears can shear a sheep and collect its wool in the turtle's inventory. Omit both aiming options.
     *
     * @param args The side or options table.
     * @return The turtle command result.
     * @throws LuaException If the side or options are invalid, including non-finite numbers.
     * @cc.tparam [opt] string|table options A side or a table of use options.
     * @cc.treturn boolean Whether the item was used.
     * @cc.treturn string|nil The reason the item could not be used.
     * @cc.usage Fire a bow on the right, using an arrow from slot 3.
     * <pre>{@code
     * turtle.select(3)
     * assert(turtle.use({ side = "right", power = 1, elevation = 15 }))
     * }</pre>
     * @cc.usage Fire a crossbow on the left, loading it from the selected slot if needed.
     * <pre>{@code
     * if not turtle.getEquippedLeft().charged then assert(turtle.use("left")) end
     * assert(turtle.use({ side = "left", elevation = 15 }))
     * }</pre>
     */
    @LuaFunction(unsafe = true)
    public final MethodResult use(IArguments args) throws LuaException {
        return use(InteractDirection.FORWARD, args);
    }

    /**
     * Use an equipped tool or the selected inventory item above the turtle. See {@link #use(IArguments)} for
     * the side and bow power options. Bows and loaded crossbows shoot straight up. You cannot supply an elevation.
     *
     * @param args The side or options table.
     * @return The turtle command result.
     * @throws LuaException If the options are invalid or include elevation.
     * @cc.tparam [opt] string|table options A side or a table with optional `side` and `power`.
     * @cc.treturn boolean Whether the item was used.
     * @cc.treturn string|nil The reason the item could not be used.
     */
    @LuaFunction(unsafe = true)
    public final MethodResult useUp(IArguments args) throws LuaException {
        return use(InteractDirection.UP, args);
    }

    /**
     * Use an equipped tool or the selected inventory item below the turtle. See {@link #use(IArguments)} for
     * the side and bow power options. Bows and loaded crossbows shoot straight down. You cannot supply an elevation.
     *
     * @param args The side or options table.
     * @return The turtle command result.
     * @throws LuaException If the options are invalid or include elevation.
     * @cc.tparam [opt] string|table options A side or a table with optional `side` and `power`.
     * @cc.treturn boolean Whether the item was used.
     * @cc.treturn string|nil The reason the item could not be used.
     */
    @LuaFunction(unsafe = true)
    public final MethodResult useDown(IArguments args) throws LuaException {
        return use(InteractDirection.DOWN, args);
    }

    private MethodResult use(InteractDirection direction, IArguments args) throws LuaException {
        String sideName;
        var options = TurtleUseOptions.DEFAULT;
        switch (args.getType(0)) {
            case "nil" -> sideName = null;
            case "string" -> sideName = args.getString(0);
            case "table" -> {
                var table = args.getTableUnsafe(0);
                sideName = table.optString("side").orElse(null);
                var power = table.optFiniteDouble("power");
                var elevation = table.optFiniteDouble("elevation");

                // Count the original Lua entries so an unrecognised field cannot silently fire a default shot.
                var fields = (sideName == null ? 0 : 1) + (power.isPresent() ? 1 : 0) + (elevation.isPresent() ? 1 : 0);
                if (table.size() != fields) throw new LuaException("Expected only 'side', 'power' and 'elevation' in use options");
                if (power.isPresent() && (power.get() < 0.1 || power.get() > 1)) {
                    throw new LuaException("Power must be between 0.1 and 1");
                }
                if (elevation.isPresent()) {
                    if (direction != InteractDirection.FORWARD) throw new LuaException("Cannot specify elevation for useUp or useDown");
                    if (elevation.get() < -90 || elevation.get() > 90) throw new LuaException("Elevation must be between -90 and 90");
                }
                options = new TurtleUseOptions(power, elevation);
            }
            default -> throw LuaValues.badArgumentOf(args, 0, "string or table");
        }

        if ("inventory".equals(sideName)) {
            if (!options.isEmpty()) return MethodResult.of(false, "Inventory items do not support aiming");
            return trackCommand(new TurtleUseCommand(direction));
        }
        var side = switch (sideName) {
            case null -> null;
            case "left" -> TurtleSide.LEFT;
            case "right" -> TurtleSide.RIGHT;
            default -> throw new LuaException("Invalid side '" + sideName + "'. Expected 'left', 'right', or 'inventory'");
        };
        return trackCommand(TurtleToolCommand.use(direction, side, options));
    }

    /**
     * Place a block or item into the world in front of the turtle.
     * <p>
     * "Placing" an item allows it to interact with blocks and entities in front of the turtle. For instance, buckets
     * can pick up and place down fluids, and wheat can be used to breed cows. If a non-placeable item uses its
     * right-click action instead, this falls back to {@link #use(IArguments)} with the inventory item.
     *
     * @param args Arguments to place.
     * @return The turtle command result.
     * @cc.tparam [opt] string text When placing a sign, set its contents to this text.
     * @cc.treturn boolean Whether the block could be placed.
     * @cc.treturn string|nil The reason the block was not placed.
     * @cc.since 1.4
     */
    @LuaFunction
    public final MethodResult place(IArguments args) throws LuaException {
        return trackCommand(new TurtlePlaceCommand(InteractDirection.FORWARD, args.getAll()));
    }

    /**
     * Place a block or item into the world above the turtle.
     *
     * @param args Arguments to place.
     * @return The turtle command result.
     * @cc.tparam [opt] string text When placing a sign, set its contents to this text.
     * @cc.treturn boolean Whether the block could be placed.
     * @cc.treturn string|nil The reason the block was not placed.
     * @cc.since 1.4
     * @see #place For more information about placing items.
     */
    @LuaFunction
    public final MethodResult placeUp(IArguments args) throws LuaException {
        return trackCommand(new TurtlePlaceCommand(InteractDirection.UP, args.getAll()));
    }

    /**
     * Place a block or item into the world below the turtle.
     *
     * @param args Arguments to place.
     * @return The turtle command result.
     * @cc.tparam [opt] string text When placing a sign, set its contents to this text.
     * @cc.treturn boolean Whether the block could be placed.
     * @cc.treturn string|nil The reason the block was not placed.
     * @cc.since 1.4
     * @see #place For more information about placing items.
     */
    @LuaFunction
    public final MethodResult placeDown(IArguments args) throws LuaException {
        return trackCommand(new TurtlePlaceCommand(InteractDirection.DOWN, args.getAll()));
    }

    /**
     * Drop the currently selected stack into the inventory in front of the turtle, or as an item into the world if
     * there is no inventory.
     *
     * @param count The number of items to drop. If not given, the entire stack will be dropped.
     * @return The turtle command result.
     * @throws LuaException If dropping an invalid number of items.
     * @cc.treturn boolean Whether items were dropped.
     * @cc.treturn string|nil The reason the no items were dropped.
     * @cc.since 1.31
     * @see #select
     */
    @LuaFunction
    public final MethodResult drop(Optional<Integer> count) throws LuaException {
        return trackCommand(new TurtleDropCommand(InteractDirection.FORWARD, checkCount(count)));
    }

    /**
     * Drop the currently selected stack into the inventory above the turtle, or as an item into the world if there is
     * no inventory.
     *
     * @param count The number of items to drop. If not given, the entire stack will be dropped.
     * @return The turtle command result.
     * @throws LuaException If dropping an invalid number of items.
     * @cc.treturn boolean Whether items were dropped.
     * @cc.treturn string|nil The reason the no items were dropped.
     * @cc.since 1.4
     * @see #select
     */
    @LuaFunction
    public final MethodResult dropUp(Optional<Integer> count) throws LuaException {
        return trackCommand(new TurtleDropCommand(InteractDirection.UP, checkCount(count)));
    }

    /**
     * Drop the currently selected stack into the inventory below the turtle, or as an item into the world if
     * there is no inventory.
     *
     * @param count The number of items to drop. If not given, the entire stack will be dropped.
     * @return The turtle command result.
     * @throws LuaException If dropping an invalid number of items.
     * @cc.treturn boolean Whether items were dropped.
     * @cc.treturn string|nil The reason the no items were dropped.
     * @cc.since 1.4
     * @see #select
     */
    @LuaFunction
    public final MethodResult dropDown(Optional<Integer> count) throws LuaException {
        return trackCommand(new TurtleDropCommand(InteractDirection.DOWN, checkCount(count)));
    }

    /**
     * Change the currently selected slot.
     * <p>
     * The selected slot is determines what slot actions like {@link #drop} or {@link #getItemCount} act on.
     *
     * @param slot The slot to select.
     * @return The turtle command result.
     * @throws LuaException If the slot is out of range.
     * @cc.treturn true When the slot has been selected.
     * @see #getSelectedSlot
     */

    @LuaFunction
    public final MethodResult select(int slot) throws LuaException {
        var actualSlot = checkSlot(slot);
        return turtle.executeCommand(turtle -> {
            turtle.setSelectedSlot(actualSlot);
            return TurtleCommandResult.success();
        });
    }

    /**
     * Get the number of items in the given slot.
     *
     * @param slot The slot we wish to check. Defaults to the {@link #select selected slot}.
     * @return The number of items in this slot.
     * @throws LuaException If the slot is out of range.
     */
    @LuaFunction
    public final int getItemCount(Optional<Integer> slot) throws LuaException {
        int actualSlot = checkSlot(slot).orElse(turtle.getSelectedSlot());
        return turtle.getInventory().getItem(actualSlot).getCount();
    }

    /**
     * Get the remaining number of items which may be stored in this stack.
     * <p>
     * For instance, if a slot contains 13 blocks of dirt, it has room for another 51.
     *
     * @param slot The slot we wish to check. Defaults to the {@link #select selected slot}.
     * @return The space left in this slot.
     * @throws LuaException If the slot is out of range.
     */
    @LuaFunction
    public final int getItemSpace(Optional<Integer> slot) throws LuaException {
        int actualSlot = checkSlot(slot).orElse(turtle.getSelectedSlot());
        var stack = turtle.getInventory().getItem(actualSlot);
        return stack.isEmpty() ? 64 : Math.min(stack.getMaxStackSize(), 64) - stack.getCount();
    }

    /**
     * Check if there is a solid block in front of the turtle. In this case, solid refers to any non-air or liquid
     * block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean If there is a solid block in front.
     */
    @LuaFunction
    public final MethodResult detect() {
        return trackCommand(new TurtleDetectCommand(InteractDirection.FORWARD));
    }

    /**
     * Check if there is a solid block above the turtle. In this case, solid refers to any non-air or liquid block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean If there is a solid block above.
     */
    @LuaFunction
    public final MethodResult detectUp() {
        return trackCommand(new TurtleDetectCommand(InteractDirection.UP));
    }

    /**
     * Check if there is a solid block below the turtle. In this case, solid refers to any non-air or liquid block.
     *
     * @return The turtle command result.
     * @cc.treturn boolean If there is a solid block below.
     */
    @LuaFunction
    public final MethodResult detectDown() {
        return trackCommand(new TurtleDetectCommand(InteractDirection.DOWN));
    }

    /**
     * Find the nearest entity in front of the turtle along the same line as {@link #attack}.
     * Only live entities which can be targeted are detected. Dropped items and fluids are ignored.
     * The search stops at block collision shapes and unloaded chunks.
     * <p>
     * Returns just `false` if nothing is found. Otherwise returns `true` and a table containing:
     * <p>
     * - `name`: the entity type, such as `"minecraft:wolf"`.
     * - `distance`: the distance in blocks from just inside the turtle's face to the first point on the hitbox.
     * - `isPlayer`: whether this entity is a player.
     * - `tamed`: `true` for a tamed wolf, cat, parrot or other `TamableAnimal`, and `false` otherwise.
     *
     * @param args The optional range.
     * @return Whether an entity was found and, if so, its details.
     * @throws LuaException If the range is not a finite number greater than 0 and at most 16.
     * @cc.tparam [opt] number range Maximum distance in blocks, greater than 0 and at most 16. Defaults to 1.5.
     * @cc.treturn boolean Whether an entity was found.
     * @cc.treturn table|nil The entity's details, if found.
     * @cc.usage Look up to eight blocks ahead.
     * <pre>{@code
     * local found, entity = turtle.detectEntity(8)
     * if found then print(entity.name, entity.distance) end
     * }</pre>
     */
    @LuaFunction(mainThread = true)
    public final Object[] detectEntity(IArguments args) throws LuaException {
        return detectEntity(InteractDirection.FORWARD, args);
    }

    /**
     * Find the nearest entity above the turtle. See {@link #detectEntity(IArguments)} for details.
     *
     * @param args The optional range.
     * @return Whether an entity was found and, if so, its details.
     * @throws LuaException If the range is not a finite number greater than 0 and at most 16.
     * @cc.tparam [opt] number range Maximum distance in blocks, greater than 0 and at most 16. Defaults to 1.5.
     * @cc.treturn boolean Whether an entity was found.
     * @cc.treturn table|nil The entity's details, if found.
     */
    @LuaFunction(mainThread = true)
    public final Object[] detectEntityUp(IArguments args) throws LuaException {
        return detectEntity(InteractDirection.UP, args);
    }

    /**
     * Find the nearest entity below the turtle. See {@link #detectEntity(IArguments)} for details.
     *
     * @param args The optional range.
     * @return Whether an entity was found and, if so, its details.
     * @throws LuaException If the range is not a finite number greater than 0 and at most 16.
     * @cc.tparam [opt] number range Maximum distance in blocks, greater than 0 and at most 16. Defaults to 1.5.
     * @cc.treturn boolean Whether an entity was found.
     * @cc.treturn table|nil The entity's details, if found.
     */
    @LuaFunction(mainThread = true)
    public final Object[] detectEntityDown(IArguments args) throws LuaException {
        return detectEntity(InteractDirection.DOWN, args);
    }

    private Object[] detectEntity(InteractDirection direction, IArguments args) throws LuaException {
        // Functions convert to null, and tables can override their type name. Only nil selects the default.
        var range = args.getType(0).equals("nil") && args.get(0) == null ? 1.5 : args.getFiniteDouble(0);
        if (range <= 0 || range > 16) throw new LuaException("Range must be greater than 0 and at most 16");

        metrics.observe(Metrics.TURTLE_OPS);
        var level = turtle.getLevel();
        var player = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction.toWorldDir(turtle)).player();
        var from = player.position();
        var hit = WorldUtil.clipEntityInLoadedChunks(level, from, player.getViewVector(1.0f), range);
        if (hit == null) return new Object[]{ false };

        var entity = hit.getEntity();
        var details = VanillaDetailRegistries.ENTITY.getBasicDetails(level.registryAccess(), entity);
        details.put("distance", from.distanceTo(hit.getLocation()));
        details.put("isPlayer", entity instanceof Player);
        details.put("tamed", entity instanceof TamableAnimal animal && animal.isTame());
        return new Object[]{ true, details };
    }

    /**
     * Check if the block in front of the turtle is equal to the item in the currently selected slot.
     *
     * @return If the block and item are equal.
     * @cc.treturn boolean If the block and item are equal.
     * @cc.since 1.31
     */
    @LuaFunction
    public final MethodResult compare() {
        return trackCommand(new TurtleCompareCommand(InteractDirection.FORWARD));
    }

    /**
     * Check if the block above the turtle is equal to the item in the currently selected slot.
     *
     * @return If the block and item are equal.
     * @cc.treturn boolean If the block and item are equal.
     * @cc.since 1.31
     */
    @LuaFunction
    public final MethodResult compareUp() {
        return trackCommand(new TurtleCompareCommand(InteractDirection.UP));
    }

    /**
     * Check if the block below the turtle is equal to the item in the currently selected slot.
     *
     * @return If the block and item are equal.
     * @cc.treturn boolean If the block and item are equal.
     * @cc.since 1.31
     */
    @LuaFunction
    public final MethodResult compareDown() {
        return trackCommand(new TurtleCompareCommand(InteractDirection.DOWN));
    }

    /**
     * Attack the entity in front of the turtle, within 1.5 blocks of its front face.
     * <p>
     * Maces strike without a smash bonus, spears jab at normal turtle reach without charging, and tridents
     * make a melee attack. Bows, crossbows and shears cannot attack.
     *
     * @param side The specific tool to use.
     * @return The turtle command result.
     * @cc.treturn boolean Whether an entity was attacked.
     * @cc.treturn string|nil The reason nothing was attacked.
     * @cc.since 1.4
     * @cc.changed 1.6 Added optional side argument.
     */
    @LuaFunction
    public final MethodResult attack(Optional<TurtleSide> side) {
        return trackCommand(TurtleToolCommand.attack(InteractDirection.FORWARD, side.orElse(null)));
    }

    /**
     * Attack the entity above the turtle. See {@link #attack} for reach and weapon details.
     *
     * @param side The specific tool to use.
     * @return The turtle command result.
     * @cc.treturn boolean Whether an entity was attacked.
     * @cc.treturn string|nil The reason nothing was attacked.
     * @cc.since 1.4
     * @cc.changed 1.6 Added optional side argument.
     */
    @LuaFunction
    public final MethodResult attackUp(Optional<TurtleSide> side) {
        return trackCommand(TurtleToolCommand.attack(InteractDirection.UP, side.orElse(null)));
    }

    /**
     * Attack the entity below the turtle. See {@link #attack} for reach and weapon details.
     *
     * @param side The specific tool to use.
     * @return The turtle command result.
     * @cc.treturn boolean Whether an entity was attacked.
     * @cc.treturn string|nil The reason nothing was attacked.
     * @cc.since 1.4
     * @cc.changed 1.6 Added optional side argument.
     */
    @LuaFunction
    public final MethodResult attackDown(Optional<TurtleSide> side) {
        return trackCommand(TurtleToolCommand.attack(InteractDirection.DOWN, side.orElse(null)));
    }

    /**
     * Suck an item from the inventory in front of the turtle, or from an item floating in the world.
     * <p>
     * This will pull items into the first acceptable slot, starting at the {@link #select currently selected} one.
     *
     * @param count The number of items to suck. If not given, up to a stack of items will be picked up.
     * @return The turtle command result.
     * @throws LuaException If given an invalid number of items.
     * @cc.treturn boolean Whether items were picked up.
     * @cc.treturn string|nil The reason the no items were picked up.
     * @cc.since 1.4
     * @cc.changed 1.6 Added an optional limit argument.
     */
    @LuaFunction
    public final MethodResult suck(Optional<Integer> count) throws LuaException {
        return trackCommand(new TurtleSuckCommand(InteractDirection.FORWARD, checkCount(count)));
    }

    /**
     * Suck an item from the inventory above the turtle, or from an item floating in the world.
     *
     * @param count The number of items to suck. If not given, up to a stack of items will be picked up.
     * @return The turtle command result.
     * @throws LuaException If given an invalid number of items.
     * @cc.treturn boolean Whether items were picked up.
     * @cc.treturn string|nil The reason the no items were picked up.
     * @cc.since 1.4
     * @cc.changed 1.6 Added an optional limit argument.
     */
    @LuaFunction
    public final MethodResult suckUp(Optional<Integer> count) throws LuaException {
        return trackCommand(new TurtleSuckCommand(InteractDirection.UP, checkCount(count)));
    }

    /**
     * Suck an item from the inventory below the turtle, or from an item floating in the world.
     *
     * @param count The number of items to suck. If not given, up to a stack of items will be picked up.
     * @return The turtle command result.
     * @throws LuaException If given an invalid number of items.
     * @cc.treturn boolean Whether items were picked up.
     * @cc.treturn string|nil The reason the no items were picked up.
     * @cc.since 1.4
     * @cc.changed 1.6 Added an optional limit argument.
     */
    @LuaFunction
    public final MethodResult suckDown(Optional<Integer> count) throws LuaException {
        return trackCommand(new TurtleSuckCommand(InteractDirection.DOWN, checkCount(count)));
    }

    /**
     * Get the maximum amount of fuel this turtle currently holds.
     *
     * @return The fuel level, or "unlimited".
     * @cc.treturn [1] number The current amount of fuel a turtle this turtle has.
     * @cc.treturn [2] "unlimited" If turtles do not consume fuel when moving.
     * @cc.since 1.4
     * @see #getFuelLimit()
     * @see #refuel(Optional)
     */
    @LuaFunction
    public final Object getFuelLevel() {
        return turtle.isFuelNeeded() ? turtle.getFuelLevel() : "unlimited";
    }

    /**
     * Refuel this turtle.
     * <p>
     * While most actions a turtle can perform (such as digging or placing blocks) are free, moving consumes fuel from
     * the turtle's internal buffer. If a turtle has no fuel, it will not move.
     * <p>
     * {@link #refuel} refuels the turtle, consuming fuel items (such as coal or lava buckets) from the currently
     * selected slot and converting them into energy. This finishes once the turtle is fully refuelled or all items have
     * been consumed.
     *
     * @param countA The maximum number of items to consume. One can pass `0` to check if an item is combustable or not.
     * @return If this turtle could be refuelled.
     * @throws LuaException If the refuel count is out of range.
     * @cc.treturn [1] true If the turtle was refuelled.
     * @cc.treturn [2] false If the turtle was not refuelled.
     * @cc.treturn [2] string The reason the turtle was not refuelled.
     * @cc.usage Refuel a turtle from the currently selected slot.
     * <pre>{@code
     * local level = turtle.getFuelLevel()
     * if level == "unlimited" then error("Turtle does not need fuel", 0) end
     *
     * local ok, err = turtle.refuel()
     * if ok then
     *   local new_level = turtle.getFuelLevel()
     *   print(("Refuelled %d, current level is %d"):format(new_level - level, new_level))
     * else
     *   printError(err)
     * end}</pre>
     * @cc.usage Check if the current item is a valid fuel source.
     * <pre>{@code
     * local is_fuel, reason = turtle.refuel(0)
     * if not is_fuel then printError(reason) end
     * }</pre>
     * @cc.since 1.4
     * @see #getFuelLevel()
     * @see #getFuelLimit()
     */
    @LuaFunction
    public final MethodResult refuel(Optional<Integer> countA) throws LuaException {
        int count = countA.orElse(Integer.MAX_VALUE);
        if (count < 0) throw new LuaException("Refuel count " + count + " out of range");
        return trackCommand(new TurtleRefuelCommand(count));
    }

    /**
     * Compare the item in the currently selected slot to the item in another slot.
     *
     * @param slot The slot to compare to.
     * @return If the items are the same.
     * @throws LuaException If the slot is out of range.
     * @cc.treturn boolean If the two items are equal.
     * @cc.since 1.4
     */
    @LuaFunction
    public final MethodResult compareTo(int slot) throws LuaException {
        return trackCommand(new TurtleCompareToCommand(checkSlot(slot)));
    }

    /**
     * Move an item from the selected slot to another one.
     *
     * @param slotArg  The slot to move this item to.
     * @param countArg The maximum number of items to move.
     * @return If the item was moved or not.
     * @throws LuaException If the slot is out of range.
     * @throws LuaException If the number of items is out of range.
     * @cc.treturn boolean If some items were successfully moved.
     * @cc.since 1.45
     */
    @LuaFunction
    public final MethodResult transferTo(int slotArg, Optional<Integer> countArg) throws LuaException {
        var slot = checkSlot(slotArg);
        var count = checkCount(countArg);
        return trackCommand(new TurtleTransferToCommand(slot, count));
    }

    /**
     * Get the currently selected slot.
     *
     * @return The current slot.
     * @cc.since 1.6
     * @see #select
     */
    @LuaFunction
    public final int getSelectedSlot() {
        return turtle.getSelectedSlot() + 1;
    }

    /**
     * Get the maximum amount of fuel this turtle can hold.
     * <p>
     * By default, robots have a limit of 100,000.
     *
     * @return The limit, or "unlimited".
     * @cc.treturn [1] number The maximum amount of fuel a turtle can hold.
     * @cc.treturn [2] "unlimited" If turtles do not consume fuel when moving.
     * @cc.since 1.6
     * @see #getFuelLevel()
     * @see #refuel(Optional)
     */
    @LuaFunction
    public final Object getFuelLimit() {
        return turtle.isFuelNeeded() ? turtle.getFuelLimit() : "unlimited";
    }

    /**
     * Equip (or unequip) an item on the left side of this turtle.
     * <p>
     * This finds the item in the currently selected slot and attempts to equip it to the left side of the turtle. The
     * previous upgrade is removed and placed into the turtle's inventory. If there is no item in the slot, the previous
     * upgrade is removed, but no new one is equipped.
     *
     * @return Whether an item was equipped or not.
     * @cc.treturn [1] true If the item was equipped.
     * @cc.treturn [2] false If we could not equip the item.
     * @cc.treturn [2] string The reason equipping this item failed.
     * @cc.since 1.6
     * @see #equipRight()
     * @see #getEquippedLeft()
     */
    @LuaFunction
    public final MethodResult equipLeft() {
        return trackCommand(new TurtleEquipCommand(TurtleSide.LEFT));
    }

    /**
     * Equip (or unequip) an item on the right side of this turtle.
     * <p>
     * This finds the item in the currently selected slot and attempts to equip it to the right side of the turtle. The
     * previous upgrade is removed and placed into the turtle's inventory. If there is no item in the slot, the previous
     * upgrade is removed, but no new one is equipped.
     *
     * @return Whether an item was equipped or not.
     * @cc.treturn [1] true If the item was equipped.
     * @cc.treturn [2] false If we could not equip the item.
     * @cc.treturn [2] string The reason equipping this item failed.
     * @cc.since 1.6
     * @see #equipLeft()
     * @see #getEquippedRight()
     */
    @LuaFunction
    public final MethodResult equipRight() {
        return trackCommand(new TurtleEquipCommand(TurtleSide.RIGHT));
    }

    /**
     * Get the upgrade currently equipped on the left of the turtle.
     * <p>
     * This returns [information about the currently equipped item][`item_details`].
     * For a crossbow, `charged` is `true` when loaded and `false` when empty.
     *
     * @return Information about the currently equipped item, or {@code nil} if no upgrade is equipped.
     * @cc.since 1.116.0
     * @cc.see item_details
     * @see #equipLeft()
     */
    @LuaFunction(mainThread = true)
    public final @Nullable Map<?, ?> getEquippedLeft() {
        return getEquipped(TurtleSide.LEFT);
    }

    /**
     * Get the upgrade currently equipped on the right of the turtle.
     * <p>
     * This returns [information about the currently equipped item][`item_details`].
     * For a crossbow, `charged` is `true` when loaded and `false` when empty.
     *
     * @return Information about the currently equipped item, or {@code nil} if no upgrade is equipped.
     * @cc.since 1.116.0
     * @cc.see item_details
     * @see #equipRight()
     */
    @LuaFunction(mainThread = true)
    public final @Nullable Map<?, ?> getEquippedRight() {
        return getEquipped(TurtleSide.RIGHT);
    }

    private @Nullable Map<String, Object> getEquipped(TurtleSide side) {
        var upgrade = turtle.getUpgrade(side);
        if (upgrade == null) return null;

        var stack = upgrade.getItem().create();
        var details = VanillaDetailRegistries.ITEM_STACK.getDetails(turtle.getLevel().registryAccess(), stack);
        if (stack.getItem() instanceof CrossbowItem) details.put("charged", CrossbowItem.isCharged(stack));
        return details;
    }

    /**
     * Get [information about the block][`block_details`] in front of the turtle.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether there is a block in front of the turtle.
     * @cc.treturn table|string Information about the block in front, or a message explaining that there is no block.
     * @cc.since 1.64
     * @cc.changed 1.76 Added block state to return value.
     * @cc.see block_details
     * @cc.usage <pre>{@code
     * local has_block, data = turtle.inspect()
     * if has_block then
     *   print(textutils.serialise(data))
     *   -- {
     *   --   name = "minecraft:oak_log",
     *   --   state = { axis = "x" },
     *   --   tags = { ["minecraft:logs"] = true, ... },
     *   -- }
     * else
     *   print("No block in front of the turtle")
     * end}</pre>
     */
    @LuaFunction
    public final MethodResult inspect() {
        return trackCommand(new TurtleInspectCommand(InteractDirection.FORWARD));
    }

    /**
     * Get [information about the block][`block_details`] above the turtle.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether there is a block above the turtle.
     * @cc.treturn table|string Information about the block above, or a message explaining that there is no block.
     * @cc.since 1.64
     * @cc.see block_details
     */
    @LuaFunction
    public final MethodResult inspectUp() {
        return trackCommand(new TurtleInspectCommand(InteractDirection.UP));
    }

    /**
     * Get [information about the block][`block_details`] below the turtle.
     *
     * @return The turtle command result.
     * @cc.treturn boolean Whether there is a block below the turtle.
     * @cc.treturn table|string Information about the block below, or a message explaining that there is no block.
     * @cc.since 1.64
     * @cc.see block_details
     */
    @LuaFunction
    public final MethodResult inspectDown() {
        return trackCommand(new TurtleInspectCommand(InteractDirection.DOWN));
    }

    /**
     * Get [information about the items][`item_details`] in the given slot.
     *
     * @param context  The Lua context
     * @param slot     The slot to get information about. Defaults to the {@link #select selected slot}.
     * @param detailed Whether to include "detailed" information. When {@code true} the method will contain much
     *                 more information about the item at the cost of taking longer to run.
     * @return The command result.
     * @throws LuaException If the slot is out of range.
     * @cc.treturn nil|table Information about the item in this slot, or {@code nil} if it is empty.
     * @cc.since 1.64
     * @cc.changed 1.90.0 Added detailed parameter.
     * @cc.usage Print the current slot, assuming it contains 13 dirt.
     *
     * <pre>{@code
     * print(textutils.serialise(turtle.getItemDetail()))
     * -- => {
     * --  name = "minecraft:dirt",
     * --  count = 13,
     * -- }
     * }</pre>
     * @cc.see item_details
     */
    @LuaFunction
    public final MethodResult getItemDetail(ILuaContext context, Optional<Integer> slot, Optional<Boolean> detailed) throws LuaException {
        int actualSlot = checkSlot(slot).orElse(turtle.getSelectedSlot());
        if (detailed.orElse(false)) {
            return context.executeMainThreadTask(() -> {
                var stack = turtle.getInventory().getItem(actualSlot);
                return new Object[]{ stack.isEmpty() ? null : VanillaDetailRegistries.ITEM_STACK.getDetails(turtle.getLevel().registryAccess(), stack) };
            });
        } else {
            var stack = turtle.getItemSnapshot(actualSlot);
            return MethodResult.of(stack.isEmpty() ? null : VanillaDetailRegistries.ITEM_STACK.getBasicDetails(turtle.getLevel().registryAccess(), stack));
        }
    }


    private static int checkSlot(int slot) throws LuaException {
        if (slot < 1 || slot > 16) throw new LuaException("Slot number " + slot + " out of range");
        return slot - 1;
    }

    private static Optional<Integer> checkSlot(Optional<Integer> slot) throws LuaException {
        return slot.isPresent() ? Optional.of(checkSlot(slot.get())) : Optional.empty();
    }

    private static int checkCount(Optional<Integer> countArg) throws LuaException {
        int count = countArg.orElse(64);
        if (count < 0 || count > 64) throw new LuaException("Item count " + count + " out of range");
        return count;
    }
}
