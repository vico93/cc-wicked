// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.shared.turtle.upgrades;

import com.mojang.serialization.MapCodec;
import dan200.computercraft.api.ComputerCraftTags;
import dan200.computercraft.api.turtle.*;
import dan200.computercraft.api.upgrades.MutableUpgradeHandle;
import dan200.computercraft.api.upgrades.UpgradeType;
import dan200.computercraft.impl.upgrades.TurtleToolSpec;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.turtle.TurtleUtil;
import dan200.computercraft.shared.turtle.core.TurtlePlayer;
import dan200.computercraft.shared.turtle.core.TurtleUseCommand;
import dan200.computercraft.shared.util.DataComponentUtil;
import dan200.computercraft.shared.util.DropConsumer;
import dan200.computercraft.shared.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

public class TurtleTool extends AbstractTurtleUpgrade {
    public static final MapCodec<TurtleTool> CODEC = TurtleToolSpec.CODEC.xmap(TurtleTool::new, x -> x.spec);

    private static final TurtleCommandResult UNBREAKABLE = TurtleCommandResult.failure("Cannot break unbreakable block");
    private static final TurtleCommandResult INEFFECTIVE = TurtleCommandResult.failure("Cannot break block with this tool");

    final TurtleToolSpec spec;
    final @Nullable TagKey<Block> breakable;

    enum WriteBack {
        NORMAL,
        TRANSFERRED,
    }

    static final class Action {
        private final TurtleCommandResult result;
        private final WriteBack writeBack;

        private Action(TurtleCommandResult result, WriteBack writeBack) {
            this.result = result;
            this.writeBack = writeBack;
        }

        static Action normal(TurtleCommandResult result) {
            return new Action(result, WriteBack.NORMAL);
        }

        static Action failure(String reason) {
            return normal(TurtleCommandResult.failure(reason));
        }

        static Action transferred() {
            return new Action(TurtleCommandResult.success(), WriteBack.TRANSFERRED);
        }

        TurtleCommandResult result() {
            return result;
        }

        WriteBack writeBack() {
            return writeBack;
        }
    }

    public TurtleTool(TurtleToolSpec spec) {
        super(TurtleUpgradeType.TOOL, spec.adjective(), spec.item());
        this.spec = spec;
        this.breakable = spec.breakable().orElse(null);
    }

    @Override
    public boolean isItemSuitable(ItemStack stack) {
        if (spec.consumeDurability() == TurtleToolDurability.NEVER && stack.isDamaged()) return false;
        if (!spec.allowEnchantments() && isEnchanted(stack)) return false;
        return true;
    }

    private static boolean isEnchanted(ItemStack stack) {
        // Only check whether the stack has been modified. We ignore components on the original item.
        var patch = stack.getComponentsPatch();
        return DataComponentUtil.isPresent(patch, DataComponents.ENCHANTMENTS, x -> !x.isEmpty())
            || DataComponentUtil.isPresent(patch, DataComponents.ATTRIBUTE_MODIFIERS, x -> !x.modifiers().isEmpty());
    }

    @Override
    public ItemStackTemplate getUpgradeItem(DataComponentPatch upgradeData) {
        // Copy upgrade data back to the item.
        var item = super.getUpgradeItem(upgradeData);
        return new ItemStackTemplate(item.item(), 1, upgradeData);
    }

    private void setToolStack(
        ITurtleAccess turtle,
        MutableUpgradeHandle<ITurtleUpgrade> upgrade,
        ItemStack tool,
        DataComponentMap components,
        ItemStack stack,
        WriteBack writeBack
    ) {
        if (writeBack == WriteBack.TRANSFERRED) return;
        if (turtle.isRemoved()) return;

        var oldStack = upgrade.getItem().create();
        var useDurability = switch (spec.consumeDurability()) {
            case NEVER -> false;
            case WHEN_ENCHANTED -> isEnchanted(oldStack);
            case ALWAYS -> true;
        };

        if (stack.isEmpty()) {
            // Vanilla sets damage to the maximum before shrinking a broken tool to zero. Only restore that
            // private working copy. A tool transferred elsewhere (e.g. to an item frame) must leave the turtle.
            var broke = tool.isEmpty() && oldStack.isDamageableItem()
                && components.getOrDefault(DataComponents.DAMAGE, 0) >= oldStack.getMaxDamage();
            if (useDurability || !broke) {
                upgrade.remove();
                return;
            }
            tool.setCount(1);
            stack = tool;
        }

        if (!getCraftingIngredient().test(stack)) return;
        if (!useDurability) stack.copyFrom(DataComponents.DAMAGE, oldStack);
        if (!isItemSuitable(stack)) return;

        // Early return if the item hasn't changed to avoid redundant syncs with the client.
        if (ItemStack.matches(stack, oldStack)) return;

        upgrade.setItem(stack);
    }

    @Override
    public TurtleCommandResult useTool(ITurtleAccess turtle, TurtleSide side, MutableUpgradeHandle<ITurtleUpgrade> handle, TurtleVerb verb, Direction direction) {
        return useTool(turtle, side, handle, verb, direction, TurtleUseOptions.DEFAULT);
    }

    @Override
    public TurtleCommandResult useTool(ITurtleAccess turtle, TurtleSide side, MutableUpgradeHandle<ITurtleUpgrade> handle, TurtleVerb verb, Direction direction, TurtleUseOptions options) {
        if (!spec.verbs().contains(verb)) return TurtleCommandResult.failure("This tool cannot " + verb.getSerializedName());

        var tool = handle.getItem().create();
        // Keep the live component view: getComponents() on a zero-count stack would return an empty map.
        var components = tool.getComponents();
        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
        var player = turtlePlayer.player();
        turtlePlayer.loadInventory(tool);
        try {
            var action = switch (verb) {
                case ATTACK -> Action.normal(attack(turtle, turtlePlayer, direction));
                case DIG -> Action.normal(dig(turtle, turtlePlayer, direction));
                case USE -> use(turtle, side, handle, handle.getItem(), turtlePlayer, direction, options);
            };
            setToolStack(turtle, handle, tool, components, player.getMainHandItem(), action.writeBack());
            return action.result();
        } finally {
            if (player.isUsingItem()) player.stopUsingItem();
            player.getInventory().clearContent();
        }
    }

    protected TurtleCommandResult checkBlockBreakable(Level world, BlockPos pos, TurtlePlayer player) {
        var state = world.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof GameMasterBlock || state.getDestroyProgress(player.player(), world, pos) <= 0) {
            return UNBREAKABLE;
        }

        return breakable == null || state.is(breakable) || isTriviallyBreakable(world, pos, state)
            ? TurtleCommandResult.success() : INEFFECTIVE;
    }

    /**
     * Attack an entity.
     *
     * @param turtle       The current turtle.
     * @param turtlePlayer The fake player holding the tool.
     * @param direction    The direction we're attacking in.
     * @return Whether an attack occurred.
     */
    private TurtleCommandResult attack(ITurtleAccess turtle, TurtlePlayer turtlePlayer, Direction direction) {
        var world = turtle.getLevel();

        // See if there is an entity present
        var player = turtlePlayer.player();
        var turtlePos = player.position();
        var rayDir = player.getViewVector(1.0f);
        var hit = WorldUtil.clip(world, turtlePos, rayDir, 1.5, null);
        var attacked = false;
        if (hit instanceof EntityHitResult entityHit) {
            var hitEntity = entityHit.getEntity();

            // Start claiming entity drops
            DropConsumer.set(hitEntity);

            // Attack the entity
            var result = PlatformHelper.get().canAttackEntity(player, hitEntity);
            if (result.consumesAction()) {
                attacked = true;
            } else if (result == InteractionResult.PASS && hitEntity.isAttackable() && !hitEntity.skipAttackInteraction(player)) {
                attacked = attack(player, direction, hitEntity);
            }

            // Stop claiming drops
            TurtleUtil.stopConsuming(turtle);
        }

        return attacked ? TurtleCommandResult.success() : TurtleCommandResult.failure("Nothing to attack here");
    }

    /**
     * Attack an entity. This is a copy of {@link Player#attack(Entity)}, with some unwanted features removed (sweeping
     * edge). This is a little limited.
     * <p>
     * Ideally we'd use attack directly (if other mods mixin to that method, we won't support their features).
     * Unfortunately,that doesn't give us any feedback to whether the attack occurred or not (and we don't want to play
     * sounds/particles).
     *
     * @param player    The fake player doing the attacking.
     * @param direction The direction the turtle is attacking.
     * @param entity    The entity to attack.
     * @return Whether we attacked or not.
     * @see Player#attack(Entity)
     */
    private boolean attack(ServerPlayer player, Direction direction, Entity entity) {
        var baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * spec.damageMultiplier();
        var tool = player.getWeaponItem();
        // A turtle never falls. Clear any cached fall distance before the mace checks for smash damage and knockback.
        if (tool.is(Items.MACE)) player.resetFallDistance();
        var source = player.damageSources().playerAttack(player);
        var bonusDamage = EnchantmentHelper.modifyDamage(player.level(), tool, entity, source, baseDamage) - baseDamage;

        // If this is a projectile, attempt to deflect it instead.
        if (entity.is(EntityTypeTags.REDIRECTABLE_PROJECTILE) && entity instanceof Projectile projectile &&
            projectile.deflect(ProjectileDeflection.AIM_DEFLECT, player, EntityReference.of(player), true, 1.0f)
        ) {
            return true;
        }

        if (baseDamage <= 0 && bonusDamage <= 0) return false;

        var entityVelocity = entity.getDeltaMovement();

        // Compute the total damage, and deal it out.
        var damage = baseDamage + bonusDamage + tool.getItem().getAttackDamageBonus(entity, baseDamage, source);
        if (!entity.hurtServer(player.level(), source, damage)) return false;

        // Special case for armor stands: attack twice to guarantee destroy
        if (entity.isAlive() && entity instanceof ArmorStand) entity.hurtServer(player.level(), source, damage);

        // Apply knockback
        var knockBack = EnchantmentHelper.modifyKnockback(player.level(), tool, entity, source, (float) player.getAttributeValue(Attributes.ATTACK_KNOCKBACK));
        if (knockBack > 0) {
            if (entity instanceof LivingEntity target) {
                target.knockback(knockBack * 0.5, -direction.getStepX(), -direction.getStepZ(), source, damage);
            } else {
                entity.push(direction.getStepX() * knockBack * 0.5, 0.1, direction.getStepZ() * knockBack * 0.5);
            }
        }

        if (entity instanceof ServerPlayer otherPlayer && entity.syncVelocity) {
            otherPlayer.connection.send(new ClientboundSetEntityMotionPacket(entity));
            entity.syncVelocity = false;
            entity.setDeltaMovement(entityVelocity);
        }

        var didHurt = entity instanceof LivingEntity target && tool.hurtEnemy(target, player);

        // Apply remaining enchantments
        EnchantmentHelper.doPostAttackEffects(player.level(), entity, source);

        // Damage the original item stack.
        if (!tool.isEmpty() && entity instanceof LivingEntity living && didHurt) {
            tool.postHurtEnemy(living, player);
        }

        return true;
    }

    private TurtleCommandResult dig(ITurtleAccess turtle, TurtlePlayer turtlePlayer, Direction direction) {
        var level = (ServerLevel) turtle.getLevel();
        var blockPosition = turtle.getPosition().relative(direction);
        if (level.isEmptyBlock(blockPosition) || WorldUtil.isLiquidBlock(level, blockPosition)) {
            return TurtleCommandResult.failure("Nothing to dig here");
        }

        var breakable = checkBlockBreakable(level, blockPosition, turtlePlayer);
        if (!breakable.isSuccess()) return breakable;

        DropConsumer.set(level, blockPosition);
        var broken = !turtlePlayer.isBlockProtected(level, blockPosition) && turtlePlayer.player().gameMode.destroyBlock(blockPosition);
        TurtleUtil.stopConsuming(turtle);

        return broken ? TurtleCommandResult.success() : TurtleCommandResult.failure("Cannot break protected block");
    }

    private static Action use(
        ITurtleAccess turtle,
        TurtleSide side,
        MutableUpgradeHandle<ITurtleUpgrade> handle,
        ItemStackTemplate original,
        TurtlePlayer turtlePlayer,
        Direction direction,
        TurtleUseOptions options
    ) {
        var player = turtlePlayer.player();
        var stack = player.getMainHandItem();
        if (stack.getItem() instanceof TridentItem trident) {
            return TurtleTrident.throwTrident(turtle, side, handle, original, player, trident, options);
        }
        if (stack.getItem() instanceof BowItem bow) {
            return Action.normal(withSelectedAmmo(turtle, player, () -> TurtleBow.shoot(player, bow, options)));
        }
        if (stack.getItem() instanceof CrossbowItem crossbow) {
            if (options.power().isPresent()) return Action.failure("Crossbows do not support power");
            return Action.normal(CrossbowItem.isCharged(stack)
                ? TurtleCrossbow.shoot(player, options)
                : withSelectedAmmo(turtle, player, () -> TurtleCrossbow.load(player, crossbow)));
        }
        if (!options.isEmpty()) return Action.failure("This tool does not support aiming");
        return Action.normal(TurtleUseCommand.use(turtle, turtlePlayer, direction));
    }

    private static TurtleCommandResult withSelectedAmmo(ITurtleAccess turtle, ServerPlayer player, Supplier<TurtleCommandResult> action) {
        // Only the weapon is loaded. Give vanilla exactly one stack to select from and let it handle consumption.
        var inventory = turtle.getInventory();
        var slot = turtle.getSelectedSlot();
        var selected = inventory.getItem(slot);
        player.setItemInHand(InteractionHand.OFF_HAND, selected.copy());
        var result = action.get();
        var remainder = player.getOffhandItem();
        if (!turtle.isRemoved() && !ItemStack.matches(selected, remainder)) {
            inventory.setItem(slot, remainder);
            inventory.setChanged();
        }
        return result;
    }

    private static boolean isTriviallyBreakable(BlockGetter reader, BlockPos pos, BlockState state) {
        return state.is(ComputerCraftTags.Blocks.TURTLE_ALWAYS_BREAKABLE)
            // Allow breaking any "instabreak" block.
            || state.getDestroySpeed(reader, pos) == 0;
    }

    @Override
    public UpgradeType<TurtleTool> getType() {
        return ModRegistry.TurtleUpgradeTypes.TOOL.get();
    }
}
