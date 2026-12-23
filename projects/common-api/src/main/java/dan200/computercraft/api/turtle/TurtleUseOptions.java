// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.api.turtle;

import java.util.Optional;

/**
 * Aiming options supplied to {@code turtle.use}, after selecting an upgrade. Even an explicit default value
 * requires a tool which supports that option.
 *
 * @param power     Requested shot power from 0.1 to 1, if specified.
 * @param elevation Degrees above the horizontal from -90 to 90, if specified. Absent for vertical actions.
 */
public record TurtleUseOptions(Optional<Double> power, Optional<Double> elevation) {
    public static final TurtleUseOptions DEFAULT = new TurtleUseOptions(Optional.empty(), Optional.empty());

    /** Returns whether the caller omitted both aiming options. */
    public boolean isEmpty() {
        return power.isEmpty() && elevation.isEmpty();
    }
}
