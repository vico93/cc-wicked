-- SPDX-FileCopyrightText: 2026 Vinícius Pontin
--
-- SPDX-License-Identifier: MPL-2.0

local function miss(...)
    assert(select("#", ...) == 1 and (...) == false, "Expected just false")
end

local invalid = { 0, -1, 16.001, 0 / 0, math.huge, -math.huge, true, "1", {}, print, setmetatable({}, { __name = "nil" }) }
for _, detect in ipairs({ turtle.detectEntity, turtle.detectEntityUp, turtle.detectEntityDown }) do
    for _, range in ipairs(invalid) do
        local ok, err = pcall(detect, range)
        assert(not ok and type(err) == "string", "Expected a Lua error for range " .. tostring(range))
    end
end

-- The cow is beyond melee reach. No tool is equipped.
miss(turtle.detectEntity())
miss(turtle.detectEntity(nil))
miss(turtle.detectEntityUp(0.25))
miss(turtle.detectEntityDown())
local result = table.pack(turtle.detectEntity(16))
assert(result.n == 2 and result[1] == true)
local entity = result[2]
assert(entity.name == "minecraft:cow" and math.abs(entity.distance - 2.07) < 0.000001)
assert(entity.isPlayer == false and entity.tamed == false)
assert(entity.health == nil and entity.displayName == nil)
miss(turtle.detectEntity(entity.distance - 0.01))
assert(turtle.detectEntity(entity.distance))
