// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin;

import dan200.computercraft.shared.platform.CommandPermission;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSetSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Help and command-tree filtering use the original sender or a suggestion context instead of ParseContext.of. */
@Mixin(PermissionProviderCheck.class)
abstract class PermissionProviderCheckMixin {
    @Shadow
    public abstract PermissionCheck test();

    @Inject(method = "test(Lnet/minecraft/server/permissions/PermissionSetSupplier;)Z", at = @At("HEAD"), cancellable = true)
    private void computercraft$checkCommand(PermissionSetSupplier context, CallbackInfoReturnable<Boolean> result) {
        if (!(test() instanceof CommandPermission check)) return;
        if (context instanceof CommandSourceStack source) {
            result.setReturnValue(check.test(source));
        } else if (context instanceof SuggestionContext suggestions && suggestions.entity() instanceof ServerPlayer player) {
            result.setReturnValue(check.test(player.createCommandSourceStack()));
        }
    }
}
