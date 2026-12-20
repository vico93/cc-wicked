// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dan200.computercraft.shared.platform.CommandPermission;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla drops the sender on both parse paths. Keep it for node and singleplayer owner checks. */
@Mixin(ParseContext.class)
interface ParseContextMixin {
    @ModifyExpressionValue(method = "of(Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/commands/ParseContext;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/CommandSourceStack;permissions()Lnet/minecraft/server/permissions/PermissionSet;"))
    private static PermissionSet computercraft$sourcePermissions(PermissionSet permissions, CommandSourceStack sender) {
        return new CommandPermission.WithSource(permissions, () -> sender);
    }

    @ModifyExpressionValue(method = "of(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/commands/ParseContext;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;permissions()Lnet/minecraft/server/permissions/PermissionSet;"))
    private static PermissionSet computercraft$playerPermissions(PermissionSet permissions, ServerPlayer sender) {
        return new CommandPermission.WithSource(permissions, sender::createCommandSourceStack);
    }
}
