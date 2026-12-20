-- SPDX-FileCopyrightText: 2026 Vinícius Pontin
--
-- SPDX-License-Identifier: MPL-2.0

test.ok("ready")
while true do
    local _, command, marker = os.pullEvent("test_dj")
    assert(shell.run("dj", command))
    test.ok(marker)
end
