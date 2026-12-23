-- SPDX-FileCopyrightText: 2026 Vinícius Pontin
--
-- SPDX-License-Identifier: MPL-2.0

local function invalid(action, arg)
    local ok, err = pcall(action, arg)
    assert(not ok and type(err) == "string", "Expected a Lua argument error")
end

local function failed(ok, reason)
    assert(ok == false and type(reason) == "string", "Expected false and a reason")
end

assert(turtle.equipLeft()) -- Axe
assert(turtle.select(2))
assert(turtle.equipRight()) -- Bow

for _, arg in ipairs({
    true, 1, "back", { "left" }, { side = "back" }, { side = false }, { angle = 10 },
    { power = "1" }, { power = {} }, { power = 0 / 0 }, { power = math.huge },
    { power = 0.099 }, { power = 1.001 }, { elevation = true }, { elevation = -math.huge },
    { elevation = 0 / 0 }, { elevation = -91 }, { elevation = 91 }, { elevation = print },
}) do
    invalid(turtle.use, arg)
end
invalid(turtle.useUp, { elevation = 0 })
invalid(turtle.useDown, { elevation = 0 })

failed(turtle.dig("right"))
failed(turtle.attack("right"))
failed(turtle.use("right")) -- Empty slot, arrows elsewhere.
assert(turtle.select(3))
failed(turtle.use({ side = "right" })) -- Wrong item, arrows elsewhere.
failed(turtle.use({ side = "inventory", elevation = 0 }))
assert(turtle.useUp({ side = "inventory" }))
assert(turtle.getItemCount() == 1)
assert(turtle.select(4))
failed(turtle.use({ side = "left", power = 1 }))
assert(turtle.getItemCount() == 6)

-- Even an explicit zero requires aiming: skip the axe without stripping the log.
assert(turtle.use({ elevation = 0 }))
assert(turtle.getItemCount() == 5)
local found, block = turtle.inspect()
assert(found and block.name == "minecraft:oak_log")

assert(turtle.use()) -- Axe wins, bow does not fire.
assert(turtle.getItemCount() == 5)
failed(turtle.use("left")) -- Already stripped. Do not fall through to the bow.
assert(turtle.useDown("left"))
assert(turtle.use({})) -- Now the axe fails and automatic dispatch tries the bow.
assert(turtle.use("right"))
assert(turtle.use({ side = "right", power = 0.1, elevation = -15 }))
assert(turtle.useUp({ power = 0.5 }))
assert(turtle.useDown({ side = "right", power = 1 }))
assert(turtle.getItemCount() == 0)
