// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import com.mojang.brigadier.exceptions.CommandSyntaxException
import dan200.computercraft.gametest.api.GameTest
import dan200.computercraft.gametest.api.Structures
import dan200.computercraft.gametest.api.immediate
import io.netty.buffer.Unpooled
import net.minecraft.commands.ParseContext
import net.minecraft.commands.SuggestionBox
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.GameTestServer
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.game.ClientboundCommandsPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.permissions.Permissions
import net.minecraft.world.level.GameType
import org.junit.jupiter.api.Assertions.*

class Command_Test {
    @GameTest(template = Structures.DEFAULT)
    fun Owner_permissions_and_command_sync(helper: GameTestHelper) = helper.immediate {
        val server = helper.level.server
        val player = helper.makeMockServerPlayer(GameType.SURVIVAL) as ServerPlayer
        val commands = server.commands

        fun parse(command: String) = commands.parseBox().parse("computercraft $command", ParseContext.of(player)).unpack()

        fun visibleCommands(): Set<String> {
            val buffer = FriendlyByteBuf(Unpooled.buffer())
            try {
                ClientboundCommandsPacket.STREAM_CODEC.encode(buffer, commands.suggestionBox().toPacket(player))
                val packet = ClientboundCommandsPacket.STREAM_CODEC.decode(buffer)
                val root = SuggestionBox.fromPacket(packet).dumpReport().asJsonObject.getAsJsonObject("children")
                return root.getAsJsonObject("computercraft").getAsJsonObject("children").keySet()
            } finally {
                buffer.release()
            }
        }

        // Exercise the report codec as well as the network codec and Brigadier adapters.
        assertTrue(commands.suggestionBox().dumpReport().asJsonObject.getAsJsonObject("children").has("computercraft"))
        parse("queue 1 event \"two words\"")
        assertThrows(CommandSyntaxException::class.java) { parse("dump") }
        assertEquals(setOf("help", "queue"), visibleCommands())

        // Only the GameTestServer fixture can simulate an owner without granting operator permissions.
        if (server !is GameTestServer) return@immediate
        val previous = server.singleplayerProfile
        try {
            server.singleplayerProfile = player.gameProfile
            assertFalse(player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            parse("dump 1")
            parse("shutdown 1 @c[]")
            parse("track dump computer_tasks server_tasks")
            parse("help track dump")
            commands.parseBox().parse("computercraft turn-on 1", ParseContext.of(player.createCommandSourceStack())).unpack()
            assertThrows(CommandSyntaxException::class.java) { parse("tp 1") }
            assertEquals(setOf("help", "queue", "dump", "turn-on", "shutdown", "track"), visibleCommands())
        } finally {
            server.singleplayerProfile = previous
        }
    }
}
