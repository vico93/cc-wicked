// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.platform;

import com.mojang.serialization.MapCodec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionSet;

import java.util.function.Predicate;
import java.util.function.Supplier;

/** A command requirement which can consult the loader's permission nodes when a sender is available. */
public final class CommandPermission implements PermissionCheck {
    private final MapCodec<CommandPermission> codec = MapCodec.unit(this);
    private final Predicate<CommandSourceStack> predicate;
    private final Predicate<PermissionSet> fallback;

    CommandPermission(Predicate<CommandSourceStack> predicate, Predicate<PermissionSet> fallback) {
        this.predicate = predicate;
        this.fallback = fallback;
    }

    public boolean test(CommandSourceStack source) {
        return predicate.test(source);
    }

    @Override
    public boolean check(PermissionSet permissions) {
        return permissions instanceof WithSource context ? test(context.source.get()) : fallback.test(permissions);
    }

    @Override
    public MapCodec<CommandPermission> codec() {
        return codec;
    }

    /** Parse contexts otherwise retain only the permission level and lose the player identity. */
    public record WithSource(PermissionSet delegate, Supplier<CommandSourceStack> source) implements PermissionSet {
        @Override
        public boolean hasPermission(Permission permission) {
            return delegate.hasPermission(permission);
        }
    }
}
