// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.command.arguments;

import com.mojang.brigadier.arguments.ArgumentType;
import dan200.computercraft.shared.command.Exceptions;
import dan200.computercraft.shared.computer.metrics.basic.AggregatedMetric;
import net.minecraft.commands.arguments.SerializableArgument;

public final class TrackingFieldArgumentType extends ChoiceArgumentType<AggregatedMetric> {
    private static final TrackingFieldArgumentType INSTANCE = new TrackingFieldArgumentType();
    public static final Type<TrackingFieldArgumentType> TYPE = SerializableArgument.singletonType(INSTANCE);

    private TrackingFieldArgumentType() {
        super(
            AggregatedMetric.aggregatedMetrics().toList(),
            AggregatedMetric::name, AggregatedMetric::displayName, Exceptions.TRACKING_FIELD_ARG_NONE
        );
    }

    public static ArgumentType<AggregatedMetric> metric() {
        return INSTANCE.toBrigadier();
    }

    @Override
    public Type<TrackingFieldArgumentType> type() {
        return TYPE;
    }
}
