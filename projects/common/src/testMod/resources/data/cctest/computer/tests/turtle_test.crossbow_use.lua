-- SPDX-FileCopyrightText: 2026 Vinícius Pontin
--
-- SPDX-License-Identifier: MPL-2.0

local function failed(ok, reason)
    assert(ok == false and type(reason) == "string", "Expected false and a reason")
end

assert(turtle.equipRight()) -- Bow on the right, crossbow already on the left.
assert(turtle.getEquippedRight().charged == nil)
assert(turtle.select(2))
failed(turtle.dig("left"))
failed(turtle.attack("left"))
failed(turtle.use({ side = "left", power = 1 }))
assert(turtle.getEquippedLeft().charged == false)
assert(turtle.getItemCount() == 2)

assert(turtle.use()) -- Load from slot 2.
assert(turtle.getEquippedLeft().charged == true)
assert(turtle.getItemCount() == 1)
failed(turtle.use({ side = "left", power = 1 }))
assert(turtle.use({ power = 1 })) -- Skip the loaded crossbow and shoot with the bow.
assert(turtle.getEquippedLeft().charged == true)
assert(turtle.getItemCount() == 0)

assert(turtle.select(3))
assert(turtle.use()) -- Fire even with an empty inventory.
assert(turtle.getEquippedLeft().charged == false)
failed(turtle.use())
