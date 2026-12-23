// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin;

import dan200.computercraft.shared.turtle.upgrades.TurtleTridentRecovery;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep an owned trident from being picked up by a player while its turtle is unloaded. */
@Mixin(AbstractArrow.class)
abstract class AbstractArrowMixin {
    @Shadow public abstract net.minecraft.world.item.ItemStack getPickupItem();

    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void computercraft$protectOwnedPickup(Player player, CallbackInfo ci) {
        if ((Object) this instanceof ThrownTrident trident && TurtleTridentRecovery.protectPickup(trident.getPickupItemStackOrigin())) ci.cancel();
    }
}
