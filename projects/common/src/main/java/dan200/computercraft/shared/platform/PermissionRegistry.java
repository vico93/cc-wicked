// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.platform;

import com.google.errorprone.annotations.OverridingMethodsMustInvokeSuper;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.serialization.MapCodec;
import dan200.computercraft.shared.command.CommandComputerCraft;
import dan200.computercraft.shared.command.UserLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSet;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * A registry of nodes in a permission system.
 * <p>
 * This acts as an abstraction layer over permission systems such Forge or Fabric's built-in permissions API.
 * <p>
 * This behaves similarly to {@link RegistrationHelper} (aka Forge's deferred registry), in that you
 * {@linkplain PlatformHelper#createPermissionRegistry()} create a registry},
 * {@linkplain #registerCommand(String, UserLevel) add nodes to it} and then finally {@linkplain #register()} all
 * created nodes.
 *
 * @see dan200.computercraft.shared.ModRegistry.Permissions
 */
public abstract class PermissionRegistry {
    private final RegistrationHelper<MapCodec<? extends PermissionCheck>> types = PlatformHelper.get().createRegistrationHelper(Registries.PERMISSION_CHECK_TYPE);
    private final List<CommandPermission> commands = new ArrayList<>();
    private boolean frozen = false;

    /**
     * Register a permission node for a command. The registered node should be of the form {@code "command." + command}.
     *
     * @param command  The name of the command. This should be one of the subcommands under the {@code /computercraft}
     *                 subcommand, and not something general.
     * @param fallback The default/fallback permission check.
     * @return The resulting predicate which should be passed to {@link ArgumentBuilder#requires(Predicate)}.
     * @see CommandComputerCraft
     */
    public final PermissionProviderCheck<CommandSourceStack> registerCommand(String command, UserLevel fallback) {
        checkNotFrozen();
        var check = new CommandPermission(
            createCommandPredicate(command, fallback),
            permissions -> fallback == UserLevel.ANYONE || permissions.hasPermission(fallback.toPermission())
        );
        commands.add(check);
        types.register("command/" + command, check::codec);
        return Commands.hasPermission(check);
    }

    protected abstract Predicate<CommandSourceStack> createCommandPredicate(String command, UserLevel fallback);

    /** The root and its help are visible if at least one subcommand is available. */
    public final PermissionProviderCheck<CommandSourceStack> anyCommand() {
        checkNotFrozen();
        var check = new CommandPermission(
            source -> commands.stream().anyMatch(command -> command.test(source)),
            permissions -> commands.stream().anyMatch(command -> command.check(permissions))
        );
        types.register("command/root", check::codec);
        return Commands.hasPermission(check);
    }

    /**
     * Check that the registry has not been frozen (namely {@link #register()} has been called). This should be called
     * before registering each node.
     */
    protected void checkNotFrozen() {
        if (frozen) throw new IllegalStateException("Permission registry has been frozen.");
    }

    /**
     * Freeze the permissions registry and register the underlying nodes.
     */
    @OverridingMethodsMustInvokeSuper
    public void register() {
        frozen = true;
        types.register();
    }
}
