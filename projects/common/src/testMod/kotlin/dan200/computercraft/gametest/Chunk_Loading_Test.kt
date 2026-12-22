// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.GameTest
import dan200.computercraft.gametest.api.Structures
import dan200.computercraft.gametest.api.immediate
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.computer.core.ChunkLoadingManager
import dan200.computercraft.shared.computer.core.ServerContext
import dan200.computercraft.shared.config.Config
import dan200.computercraft.shared.config.ConfigSpec
import dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.GameTestServer
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class Chunk_Loading_Test {
    @GameTest(template = Structures.DEFAULT)
    fun Device_tickets_follow_config_and_lifecycle(helper: GameTestHelper) = helper.immediate {
        val server = helper.level.server
        // Avoid the forced chunks around the GameTest structures. Keep the config overrides within one server tick.
        val level = checkNotNull(server.getLevel(Level.NETHER))
        val manager = ServerContext.get(server).chunkLoading()
        val originalComputerSetting = Config.enableComputerChunkLoading
        val originalRobotSetting = Config.enableTurtleChunkLoading
        if (server is GameTestServer) {
            assertFalse(ConfigSpec.computerChunkLoading.get() || originalComputerSetting, "Computers default to off")
            assertFalse(ConfigSpec.turtleChunkLoading.get() || originalRobotSetting, "Robots default to off")
        }

        val anchor = helper.absolutePos(BlockPos(2, 1, 2)).offset(1_000_000, 0, 1_000_000)
        val testChunkPos = ChunkPos.containing(anchor)
        val testChunk = testChunkPos.pack()
        val origin = BlockPos(testChunkPos.minBlockX, 160, testChunkPos.minBlockZ)
        val computerOne = origin.offset(2, 0, 2)
        val computerTwo = computerOne.east()
        val commandComputer = computerTwo.east()
        val robot = commandComputer.east()
        val sourcePos = origin.offset(15, 0, 8)
        val destinationPos = sourcePos.east()
        val destinationChunk = ChunkPos.pack(destinationPos)
        val chunk = level.getChunk(testChunkPos.x, testChunkPos.z)
        val positions = listOf(computerOne, computerTwo, commandComputer, robot, sourcePos, destinationPos)
        assertFalse(level.forceLoadedChunks.contains(testChunk) || level.forceLoadedChunks.contains(destinationChunk))
        assertTrue(positions.all { level.isEmptyBlock(it) }, "Expected empty space above the Nether ceiling")

        fun configure(computers: Boolean, robots: Boolean) {
            Config.enableComputerChunkLoading = computers
            Config.enableTurtleChunkLoading = robots
            ServerContext.reloadConfig()
        }

        // A FULL test chunk need not tick on its own. Invoke the actual server ticker, including for powered-off devices.
        fun <T : BlockEntity> tick(pos: BlockPos, type: BlockEntityType<T>) {
            val entity = level.getBlockEntity(pos, type).orElseThrow()
            val state = entity.blockState
            checkNotNull(state.getTicker(level, type)).tick(level, pos, state, entity)
        }

        fun place(pos: BlockPos, block: Block) {
            level.setBlockAndUpdate(pos, block.defaultBlockState())
            tick(pos, checkNotNull(level.getBlockEntity(pos)).type)
        }

        fun remove(pos: BlockPos) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
        }

        try {
            configure(computers = false, robots = false)
            place(computerOne, ModRegistry.Blocks.COMPUTER_NORMAL.get())
            tick(computerOne, ModRegistry.BlockEntities.COMPUTER_NORMAL.get())
            place(computerTwo, ModRegistry.Blocks.COMPUTER_NORMAL.get())
            place(commandComputer, ModRegistry.Blocks.COMPUTER_COMMAND.get())
            place(robot, ModRegistry.Blocks.TURTLE_NORMAL.get())
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Both settings are disabled")

            configure(computers = true, robots = false)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "A normal computer forces its chunk")
            remove(computerOne)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "Another normal computer still owns the chunk")
            remove(computerTwo)
            assertFalse(level.forceLoadedChunks.contains(testChunk), "A command computer and a disabled robot cannot retain the ticket")

            level.setBlockAndUpdate(computerTwo, ModRegistry.Blocks.COMPUTER_NORMAL.get().defaultBlockState())
            manager.onChunkLoad(chunk)
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Ordinary chunks wait for the first device tick")
            tick(computerTwo, ModRegistry.BlockEntities.COMPUTER_NORMAL.get())
            assertTrue(level.forceLoadedChunks.contains(testChunk), "A newly placed computer registers on tick")
            configure(computers = false, robots = false)
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Disabling computers releases the ticket")

            configure(computers = true, robots = true)
            configure(computers = false, robots = true)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "The robot retains the shared ticket")
            remove(computerTwo)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "A robot forces its chunk independently")
            configure(computers = false, robots = false)
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Disabling robots releases the ticket")
            configure(computers = false, robots = true)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "Re-enabling robots restores the ticket")

            // Reproduce startup ordering with the level's saved ownership and an empty live index.
            manager.onChunkUnload(chunk)
            val restarting = ChunkLoadingManager(server)
            restarting.onChunkTicketLevelChanged(level, testChunk)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "An early ticket callback must preserve ownership")
            restarting.reconcileStartup()
            assertTrue(level.forceLoadedChunks.contains(testChunk), "Startup keeps a ticket with a live robot")
            manager.onChunkTicketLevelChanged(level, testChunk)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "A late chunk load may still be pending")
            manager.onChunkLoad(chunk)
            remove(robot)
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Removing the last robot releases its restored ticket")

            place(robot, ModRegistry.Blocks.TURTLE_NORMAL.get())
            manager.onChunkUnload(chunk)
            remove(robot)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "Unloading alone must preserve the saved ticket")
            ChunkLoadingManager(server).reconcileStartup()
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Startup releases an owned chunk with no eligible device")

            place(robot, ModRegistry.Blocks.TURTLE_NORMAL.get())
            manager.onChunkUnload(chunk)
            // Simulate an operator changing the server config between runs, without a live reload.
            Config.enableTurtleChunkLoading = false
            ChunkLoadingManager(server).reconcileStartup()
            assertFalse(level.forceLoadedChunks.contains(testChunk), "Disabled startup releases a saved ticket even with a live robot")
            remove(robot)

            configure(computers = false, robots = true)
            level.setChunkForced(testChunkPos.x, testChunkPos.z, true)
            place(robot, ModRegistry.Blocks.TURTLE_NORMAL.get())
            remove(robot)
            configure(computers = false, robots = false)
            assertTrue(level.forceLoadedChunks.contains(testChunk), "A pre-existing vanilla force survives removal and disable")
            level.setChunkForced(testChunkPos.x, testChunkPos.z, false)

            configure(computers = false, robots = true)
            level.getChunk(destinationPos)
            place(sourcePos, ModRegistry.Blocks.TURTLE_NORMAL.get())
            assertTrue(level.forceLoadedChunks.contains(testChunk), "The robot's current chunk is forced")
            assertFalse(level.forceLoadedChunks.contains(destinationChunk), "The adjacent loaded chunk has no forced ticket")
            val turtle = level.getBlockEntity(sourcePos) as TurtleBlockEntity
            val unloaded = sourcePos.offset(4096, 0, 0)
            assertFalse(level.isLoaded(unloaded), "Expected a distant unloaded destination")
            assertFalse(turtle.access.teleportTo(level, unloaded), "An unloaded destination blocks movement")
            assertTrue(level.forceLoadedChunks.contains(testChunk), "A failed move retains the source ticket")
            assertFalse(level.isLoaded(unloaded), "The failed move left the destination unloaded")
            assertTrue(level.isLoaded(destinationPos), "The neighboring chunk was preloaded")
            assertTrue(turtle.access.teleportTo(level, destinationPos), "The robot moves into the already-loaded destination chunk")
            assertFalse(level.forceLoadedChunks.contains(testChunk), "The source chunk is released after transfer")
            assertTrue(level.forceLoadedChunks.contains(destinationChunk), "The destination chunk is forced after transfer")
            remove(destinationPos)
            assertFalse(level.forceLoadedChunks.contains(destinationChunk), "Removing the moved robot releases its chunk")
        } finally {
            configure(originalComputerSetting, originalRobotSetting)
            positions.forEach(::remove)
            level.setChunkForced(testChunkPos.x, testChunkPos.z, false)
            level.setChunkForced(ChunkPos.getX(destinationChunk), ChunkPos.getZ(destinationChunk), false)
        }
    }
}
