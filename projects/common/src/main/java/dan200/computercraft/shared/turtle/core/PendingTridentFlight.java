// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.turtle.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.UUID;

/** Metadata for one physical trident currently outside a turtle. */
public record PendingTridentFlight(UUID flight, UUID projectile, int side, State state) {
    public enum State { OUT, RETURNING }

    public static final Codec<PendingTridentFlight> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("flight").forGetter(PendingTridentFlight::flight),
        UUIDUtil.CODEC.fieldOf("projectile").forGetter(PendingTridentFlight::projectile),
        Codec.INT.fieldOf("side").forGetter(PendingTridentFlight::side),
        Codec.STRING.xmap(State::valueOf, State::name).fieldOf("state").forGetter(PendingTridentFlight::state)
    ).apply(i, PendingTridentFlight::new));
}
