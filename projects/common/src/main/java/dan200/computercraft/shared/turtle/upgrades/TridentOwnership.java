// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.upgrades;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Metadata carried by a Loyalty trident while it is away from its turtle. */
public record TridentOwnership(UUID turtle, UUID flight, int side) {
    public static final Codec<TridentOwnership> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("turtle").forGetter(TridentOwnership::turtle),
        UUIDUtil.CODEC.fieldOf("flight").forGetter(TridentOwnership::flight),
        Codec.INT.fieldOf("side").forGetter(TridentOwnership::side)
    ).apply(i, TridentOwnership::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, TridentOwnership> STREAM_CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, TridentOwnership::turtle,
        UUIDUtil.STREAM_CODEC, TridentOwnership::flight,
        ByteBufCodecs.VAR_INT, TridentOwnership::side,
        TridentOwnership::new
    );

    public static @Nullable TridentOwnership get(ItemStack stack) {
        return stack.get(dan200.computercraft.shared.ModRegistry.DataComponents.TRIDENT_OWNERSHIP.get());
    }
}
