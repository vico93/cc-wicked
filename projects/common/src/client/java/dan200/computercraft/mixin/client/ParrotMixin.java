// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin.client;

import dan200.computercraft.client.sound.DiskDriveMusic;
import net.minecraft.world.entity.animal.parrot.Parrot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla clears non-jukebox positions every aiStep. There is no callback or block tag for this check, so renew
 * the record notification after it runs, only while a drive is playing in range. Vanilla handles clearing it.
 */
@Mixin(Parrot.class)
abstract class ParrotMixin {
    @Inject(method = "aiStep", at = @At("RETURN"))
    private void computercraft$danceToDiskDrive(CallbackInfo ci) {
        var parrot = (Parrot) (Object) this;
        if (parrot.level().isClientSide()) DiskDriveMusic.notifyParrot(parrot);
    }
}
