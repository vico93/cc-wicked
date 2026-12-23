// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import com.mojang.authlib.GameProfile
import com.mojang.blaze3d.platform.InputConstants
import dan200.computercraft.api.ComputerCraftAPI
import dan200.computercraft.api.ComputerCraftTags
import dan200.computercraft.api.detail.ComponentDetailProvider
import dan200.computercraft.api.detail.VanillaDetailRegistries
import dan200.computercraft.api.lua.ObjectArguments
import dan200.computercraft.api.turtle.ITurtleUpgrade
import dan200.computercraft.api.turtle.TurtleSide
import dan200.computercraft.api.turtle.TurtleUseOptions
import dan200.computercraft.api.upgrades.UpgradeHandle
import dan200.computercraft.core.apis.PeripheralAPI
import dan200.computercraft.core.apis.TermAPI
import dan200.computercraft.core.metrics.MetricsObserver
import dan200.computercraft.gametest.api.*
import dan200.computercraft.gametest.core.TestHooks
import dan200.computercraft.impl.TurtleUpgrades
import dan200.computercraft.impl.UpgradeData
import dan200.computercraft.mixin.gametest.GameTestHelperAccessor
import dan200.computercraft.mixin.gametest.GameTestInfoAccessor
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.media.items.PrintoutData
import dan200.computercraft.shared.peripheral.modem.wired.CableBlock
import dan200.computercraft.shared.peripheral.modem.wired.CableModemVariant
import dan200.computercraft.shared.peripheral.monitor.MonitorBlock
import dan200.computercraft.shared.peripheral.monitor.MonitorEdgeState
import dan200.computercraft.shared.turtle.apis.TurtleAPI
import dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity
import dan200.computercraft.shared.turtle.core.InteractDirection
import dan200.computercraft.shared.turtle.core.TurtleAccessInternal
import dan200.computercraft.shared.turtle.core.TurtleBrain
import dan200.computercraft.shared.turtle.core.TurtleCraftCommand
import dan200.computercraft.shared.turtle.core.TurtleEquipCommand
import dan200.computercraft.shared.turtle.core.TurtlePlayer
import dan200.computercraft.shared.turtle.core.TurtleToolCommand
import dan200.computercraft.shared.turtle.inventory.TurtleMenu
import dan200.computercraft.shared.turtle.inventory.UpgradeSlot
import dan200.computercraft.shared.turtle.items.TurtleItem
import dan200.computercraft.shared.util.DataComponentUtil
import dan200.computercraft.shared.util.WaterloggableHelpers
import dan200.computercraft.test.core.assertArrayEquals
import dan200.computercraft.test.core.computer.LuaTaskContext
import dan200.computercraft.test.core.computer.getApi
import dan200.computercraft.test.shared.ItemStackMatcher.isStack
import net.minecraft.client.gui.components.inventory.SlotGroup
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.TicketType
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.decoration.ItemFrame
import net.minecraft.world.entity.item.PrimedTnt
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.BowItem
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemStackTemplate
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ChargedProjectiles
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.GameType
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.BeehiveBlock
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.ComposterBlock
import net.minecraft.world.level.block.FenceBlock
import net.minecraft.world.level.block.entity.SignBlockEntity
import net.minecraft.world.level.block.entity.SignTextSlot
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.phys.Vec3
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.array
import org.hamcrest.Matchers.instanceOf
import org.junit.jupiter.api.Assertions.*
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds

class Turtle_Test {
    @GameTest
    fun Unequip_refreshes_peripheral(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertTrue(getApi<TermAPI>().getIsColour(), "Robot should have a colour terminal")
            getApi<PeripheralAPI>().getType("right").assertArrayEquals("modem", message = "Starts with a modem")
            turtle.equipRight().await()
            getApi<PeripheralAPI>().getType("right").assertArrayEquals("drive", message = "Unequipping gives a drive")
        }
    }

    /**
     * Checks turtles can sheer sheep (and drop items)
     *
     * @see [#537](https://github.com/cc-tweaked/CC-Tweaked/issues/537)
     */
    @GameTest
    fun Shears_sheep(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Shears the sheep")

            assertEquals("minecraft:white_wool", getTurtleItemDetail(2)["name"])
        }
    }

    /**
     * Checks turtles can place lava.
     *
     * @see [#518](https://github.com/cc-tweaked/CC-Tweaked/issues/518)
     */
    @GameTest
    fun Place_lava(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Placed lava")
        }
        thenExecute { helper.assertBlockPresent(Blocks.LAVA, BlockPos(2, 1, 2)) }
    }

    /**
     * Checks turtles can write to signs.
     *
     * @see [#1611](https://github.com/cc-tweaked/CC-Tweaked/issues/1611)
     */
    @GameTest
    fun Place_sign(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments("Test\nmessage")).await()
                .assertArrayEquals(true, message = "Placed sign")
        }
        thenExecute {
            val sign = helper.getBlockEntity(BlockPos(2, 1, 1), SignBlockEntity::class.java)
            val signText = sign.getText(SignTextSlot.FRONT).getMessages(false)
            val lines = listOf("", "Test", "message", "")
            for ((i, line) in lines.withIndex()) {
                assertEquals(line, signText[i].string, "Line $i")
            }
        }
    }

    /**
     * Checks that turtles can place boats. These are not a [BlockItem], and so behave slightly differently.
     *
     * See [ComputerCraftTags.Items.TURTLE_CAN_PLACE].
     */
    @GameTest
    fun Place_boat(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(ObjectArguments()).await().assertArrayEquals(true, message = "Placed boat")
        }
        thenExecute { helper.assertEntityPresent(EntityTypes.OAK_BOAT) }
    }

    /**
     * Checks that turtles can place items into composters.
     *
     * See [ComputerCraftTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_into_composter(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await().assertArrayEquals(true, message = "Placed pumpkin pie")
            turtle.getItemDetail(context, Optional.empty(), Optional.empty()).await().assertArrayEquals(
                mapOf("name" to "minecraft:pumpkin_pie", "count" to 1),
            )
        }
        thenExecute {
            helper.assertBlockHas(BlockPos(2, 1, 2), ComposterBlock.LEVEL, 2)
        }
    }

    /**
     * Checks that turtles cannot place items into non-adjacent blocks.
     *
     * See [ComputerCraftTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_into_composter_non_adjacent(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await()
                .assertArrayEquals(false, "Cannot place item here", message = "Failed to place item")
        }
        thenExecute {
            helper.assertBlockHas(BlockPos(2, 1, 3), ComposterBlock.LEVEL, 0)
        }
    }

    /**
     * Checks that turtles can place bottles into beehives.
     *
     * See [ComputerCraftTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_into_beehive(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await().assertArrayEquals(true, message = "Placed pumpkin pie")
            turtle.getItemDetail(context, Optional.of(1), Optional.empty()).await().assertArrayEquals(
                mapOf("name" to "minecraft:glass_bottle", "count" to 63),
            )
            turtle.getItemDetail(context, Optional.of(2), Optional.empty()).await().assertArrayEquals(
                mapOf("name" to "minecraft:honey_bottle", "count" to 1),
            )
        }
        thenExecute {
            helper.assertBlockHas(BlockPos(2, 1, 2), BeehiveBlock.HONEY_LEVEL, 0)
        }
    }

    /**
     * Checks that turtles cannot use arbitrary blocks with `place()`.
     *
     * See [ComputerCraftTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_does_not_use(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await()
                .assertArrayEquals(false, "Cannot place block here", message = "Failed to place item")
        }
    }

    /**
     * Checks that calling [net.minecraft.world.item.Item.use] will not place blocks too far away.
     *
     * This is caused by items using [net.minecraft.world.item.Item.getPlayerPOVHitResult] to perform a ray trace, which
     * ignores turtle's reduced reach distance.
     *
     * @see [#1497](https://github.com/cc-tweaked/CC-Tweaked/issues/1497)
     */
    @GameTest(required = false)
    fun Place_use_reach_limit(helper: GameTestHelper) = helper.sequence {
        // FIXME(1.21.4): This currently fails on 1.21.4 for unclear reasons — the contents of BucketItem.use and
        //  getPlayerPOVHitResult don't appear to have changed significantly.
        thenOnComputer {
            turtle.placeDown(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Placed water")
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 2))
            helper.assertBlockHas(BlockPos(2, 4, 2), BlockStateProperties.WATERLOGGED, true)
        }
    }

    /**
     * Checks turtles can place when waterlogged.
     *
     * @see [#385](https://github.com/cc-tweaked/CC-Tweaked/issues/385)
     */
    @GameTest
    fun Place_waterlogged(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Placed oak fence")
        }
        thenExecute {
            helper.assertBlockIs(BlockPos(2, 1, 2)) { it.block == Blocks.OAK_FENCE && it.getValue(FenceBlock.WATERLOGGED) }
        }
    }

    /**
     * Checks turtles can pick up lava
     *
     * @see [#297](https://github.com/cc-tweaked/CC-Tweaked/issues/297)
     */
    @GameTest
    fun Gather_lava(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Picked up lava")

            assertEquals("minecraft:lava_bucket", getTurtleItemDetail()["name"])
        }
        thenExecute { helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 2)) }
    }

    /**
     * Checks turtles can hoe dirt with `use`.
     *
     * @see [#258](https://github.com/cc-tweaked/CC-Tweaked/issues/258)
     */
    @GameTest
    fun Hoe_dirt(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.use(ObjectArguments()).await().assertArrayEquals(true, message = "Used hoe") }
        thenExecute { helper.assertBlockPresent(Blocks.FARMLAND, BlockPos(1, 1, 1)) }
    }

    /**
     * Checks turtles can hoe dirt with a block gap below them using `useDown`.
     *
     * @see [#1527](https://github.com/cc-tweaked/CC-Tweaked/issues/1527)
     */
    @GameTest
    fun Hoe_dirt_below(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.useDown(ObjectArguments()).await().assertArrayEquals(true, message = "Used hoe") }
        thenExecute { helper.assertBlockPresent(Blocks.FARMLAND, BlockPos(1, 0, 1)) }
    }

    /**
     * Checks turtles cannot hoe dirt with a block gap in front of them.
     */
    @GameTest
    fun Hoe_dirt_distant(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.use(ObjectArguments()).await()
                .assertArrayEquals(false, "Cannot use item here", message = "Used hoe")
        }
        thenExecute { helper.assertBlockPresent(Blocks.DIRT, BlockPos(1, 1, 2)) }
    }

    /**
     * Checks shovels make grass paths with `use`.
     */
    @GameTest
    fun Use_shovel(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.use(ObjectArguments()).await().assertArrayEquals(true, message = "Used shovel") }
        thenExecute { helper.assertBlockPresent(Blocks.DIRT_PATH, BlockPos(1, 1, 1)) }
    }

    /**
     * Checks `dig` breaks grass blocks instead of using the shovel to make a path.
     */
    @GameTest
    fun Dig_breaks_grass(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty()).await().assertArrayEquals(true, message = "Dug grass block") }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(1, 1, 1))
            helper.assertContainerExactly(BlockPos(1, 1, 0), listOf(ItemStack(Items.DIRT)))
        }
    }

    /**
     * Checks axes strip logs with `use`.
     */
    @GameTest
    fun Use_axe(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.use(ObjectArguments()).await().assertArrayEquals(true, message = "Used axe") }
        thenExecute { helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, BlockPos(1, 1, 1)) }
    }

    /**
     * Checks `use("inventory")` fills an empty bucket from a water source.
     */
    @GameTest
    fun Use_inventory_bucket(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.use(ObjectArguments("inventory")).await().assertArrayEquals(true, message = "Filled bucket")
            assertEquals("minecraft:water_bucket", getTurtleItemDetail()["name"])
        }
        thenExecute { helper.assertBlockPresent(Blocks.AIR, BlockPos(1, 1, 1)) }
    }

    /** Exercise the actual Lua argument conversions and dispatch, including values Java maps cannot represent. */
    @GameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Use_options(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        val label = getComputerLabel()
        thenExecute {
            helper.setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
            val block = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            block.direction = Direction.SOUTH
            helper.setBlock(pos.south(), Blocks.OAK_LOG)
            helper.setBlock(pos.above(), Blocks.OAK_LOG)
            helper.setBlock(pos.below(), Blocks.OAK_LOG)
            helper.setContainerItem(pos, 0, ItemStack(Items.DIAMOND_AXE))
            helper.setContainerItem(pos, 1, ItemStack(Items.BOW))
            helper.setContainerItem(pos, 2, ItemStack(Items.IRON_AXE))
            helper.setContainerItem(pos, 3, ItemStack(Items.ARROW, 6))
            block.computerID = 0 // Run the CraftOS test script.
            block.label = label
            block.createServerComputer().turnOn()
        }
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, pos.south())
            helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, pos.above())
            helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, pos.below())
        }
    }

    private fun GameTestHelper.equipTool(stack: ItemStack, pos: BlockPos = BlockPos(2, 2, 2)): TurtleBrain {
        setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
        val brain = getBlockEntity(pos, TurtleBlockEntity::class.java).access as TurtleBrain
        brain.direction = Direction.SOUTH
        brain.setUpgrade(TurtleSide.LEFT, TurtleUpgrades.instance().get(level.registryAccess(), stack)!!)
        return brain
    }

    /** Inspect each shot before the world has a chance to tick the projectile. */
    @GameTest(template = Structures.DEFAULT)
    fun Bow_trajectory(helper: GameTestHelper) = helper.immediate {
        val brain = helper.equipTool(ItemStack(Items.BOW))
        val player = TurtlePlayer.get(brain).player()
        brain.selectedSlot = 7
        brain.inventory.setItem(0, ItemStack(Items.ARROW, 12))
        brain.inventory.setItem(7, ItemStack(Items.ARROW, 5))

        fun shoot(direction: InteractDirection, power: Double? = null, elevation: Double? = null) {
            val options = TurtleUseOptions(Optional.ofNullable(power), Optional.ofNullable(elevation))
            val result = TurtleToolCommand.use(direction, null, options).execute(brain)
            assertTrue(result.isSuccess, result.errorMessage)
            assertFalse(player.isUsingItem)
            assertTrue(player.inventory.isEmpty)
        }

        shoot(InteractDirection.FORWARD)
        helper.getEntity(EntityTypes.ARROW).run {
            assertTrue(isCritArrow)
            assertEquals(3.0, deltaMovement.z, 0.1)
            assertEquals(0.0, deltaMovement.y, 0.1)
            discard()
        }
        assertEquals(4, brain.getItemSnapshot(7).count)

        shoot(InteractDirection.FORWARD, power = 0.5, elevation = 30.0)
        helper.getEntity(EntityTypes.ARROW).run {
            assertFalse(isCritArrow)
            val speed = BowItem.getPowerForTime(12) * 3.0
            assertEquals(speed, deltaMovement.length(), 0.06)
            assertEquals(speed / 2, deltaMovement.y, 0.06)
            assertTrue(deltaMovement.z > 1)
            discard()
        }
        shoot(InteractDirection.FORWARD, elevation = -30.0)
        helper.getEntity(EntityTypes.ARROW).run {
            assertEquals(-1.5, deltaMovement.y, 0.1)
            discard()
        }
        shoot(InteractDirection.UP, power = 0.1)
        helper.getEntity(EntityTypes.ARROW).run {
            assertEquals(BowItem.getPowerForTime(3) * 3.0, deltaMovement.y, 0.02)
            discard()
        }
        shoot(InteractDirection.DOWN, power = 1.0)
        helper.getEntity(EntityTypes.ARROW).run {
            assertEquals(-3.0, deltaMovement.y, 0.1)
            discard()
        }
        assertTrue(brain.inventory.getItem(7).isEmpty)
        assertEquals(12, brain.inventory.getItem(0).count)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Trident_throw_transfers_upgrade(helper: GameTestHelper) = helper.immediate {
        val trident = ItemStack(Items.TRIDENT)
        trident.enchant(helper.level.registryAccess().getOrThrow(Enchantments.CHANNELING), 1)
        val brain = helper.equipTool(trident)
        val player = TurtlePlayer.get(brain).player()

        val options = TurtleUseOptions(Optional.empty(), Optional.of(15.0))
        val result = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT, options).execute(brain)
        assertTrue(result.isSuccess, result.errorMessage)
        assertNull(brain.getUpgrade(TurtleSide.LEFT), "A successful throw removes the upgrade")
        assertTrue(player.inventory.isEmpty, "The cached fake player is clean")
        val projectiles = helper.getEntities(EntityTypes.TRIDENT)
        assertEquals(1, projectiles.size, "Exactly one trident projectile is spawned")
        val projectile = projectiles.single()
        assertTrue(projectile.pickupItemStackOrigin.`is`(Items.TRIDENT))
        assertEquals(1, projectile.pickupItemStackOrigin.count)
        assertEquals(1, projectile.pickupItemStackOrigin.damageValue, "Vanilla throw wear belongs to the projectile item")
        assertEquals(1, EnchantmentHelper.getItemEnchantmentLevel(
            helper.level.registryAccess().getOrThrow(Enchantments.CHANNELING), projectile.pickupItemStackOrigin,
        ))
        assertTrue(projectile.deltaMovement.y > 0, "Positive elevation aims upward")
    }

    @GameTest(template = Structures.DEFAULT)
    fun Trident_throw_accepts_loyalty_rejects_riptide(helper: GameTestHelper) = helper.immediate {
        run {
            val trident = ItemStack(Items.TRIDENT)
            trident.enchant(helper.level.registryAccess().getOrThrow(Enchantments.LOYALTY), 1)
            val brain = helper.equipTool(trident)
            val result = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain)
            assertTrue(result.isSuccess, result.errorMessage)
            assertNull(brain.getUpgrade(TurtleSide.LEFT))
            assertEquals(1, brain.tridentFlights.size)
            assertNotNull(helper.getEntities(EntityTypes.TRIDENT).single().pickupItemStackOrigin.get(ModRegistry.DataComponents.TRIDENT_OWNERSHIP.get()))
            helper.getEntities(EntityTypes.TRIDENT).single().discard()
        }
        run {
            val enchantment = Enchantments.RIPTIDE
            val trident = ItemStack(Items.TRIDENT)
            trident.enchant(helper.level.registryAccess().getOrThrow(enchantment), 1)
            val brain = helper.equipTool(trident)
            val result = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain)
            assertFalse(result.isSuccess, "$enchantment must be rejected")
            assertNotNull(result.errorMessage)
            helper.assertUpgradeItem(trident, brain.getUpgrade(TurtleSide.LEFT)!!)
            helper.assertEntityNotPresent(EntityTypes.TRIDENT)
            assertFalse(TurtlePlayer.get(brain).player().isUsingItem)
            assertTrue(TurtlePlayer.get(brain).player().inventory.isEmpty)
        }
    }

    @GameTest(template = Structures.DEFAULT)
    fun Trident_throw_rejected_power_preserves_upgrade(helper: GameTestHelper) = helper.immediate {
        val trident = ItemStack(Items.TRIDENT)
        trident.set(DataComponents.CUSTOM_NAME, Component.literal("Unchanged trident"))
        val brain = helper.equipTool(trident)
        val options = TurtleUseOptions(Optional.of(1.0), Optional.empty())

        val result = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT, options).execute(brain)
        assertFalse(result.isSuccess)
        assertNotNull(result.errorMessage)
        helper.assertUpgradeItem(trident, brain.getUpgrade(TurtleSide.LEFT)!!)
        helper.assertEntityNotPresent(EntityTypes.TRIDENT)
        assertFalse(TurtlePlayer.get(brain).player().isUsingItem)
        assertTrue(TurtlePlayer.get(brain).player().inventory.isEmpty)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Trident_throw_failed_use_preserves_upgrade(helper: GameTestHelper) = helper.immediate {
        val trident = ItemStack(Items.TRIDENT)
        trident.damageValue = trident.maxDamage - 1
        val brain = helper.equipTool(trident)

        val result = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain)
        assertFalse(result.isSuccess)
        assertNotNull(result.errorMessage)
        helper.assertUpgradeItem(trident, brain.getUpgrade(TurtleSide.LEFT)!!)
        helper.assertEntityNotPresent(EntityTypes.TRIDENT)
        val player = TurtlePlayer.get(brain).player()
        assertFalse(player.isUsingItem)
        assertTrue(player.inventory.isEmpty)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Bow_infinity(helper: GameTestHelper) = helper.immediate {
        val bow = ItemStack(Items.BOW)
        bow.enchant(helper.level.registryAccess().getOrThrow(Enchantments.INFINITY), 1)
        val brain = helper.equipTool(bow)
        val player = TurtlePlayer.get(brain).player()
        val command = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT)
        brain.inventory.setItem(0, ItemStack(Items.ARROW))
        brain.selectedSlot = 1
        for (wrong in listOf(ItemStack.EMPTY, ItemStack(Items.DIRT))) {
            brain.inventory.setItem(1, wrong)
            val result = command.execute(brain)
            assertFalse(result.isSuccess)
            assertNotNull(result.errorMessage)
            helper.assertEntityNotPresent(EntityTypes.ARROW)
            assertTrue(ItemStack.matches(wrong, brain.inventory.getItem(1)))
            assertFalse(player.isUsingItem)
            assertTrue(player.inventory.isEmpty)
        }
        helper.assertUpgradeItem(bow, brain.getUpgrade(TurtleSide.LEFT)!!)

        brain.selectedSlot = 0
        assertTrue(command.execute(brain).isSuccess)
        helper.getEntity(EntityTypes.ARROW).discard()
        assertEquals(1, brain.inventory.getItem(0).count)
        brain.selectedSlot = 1
        brain.inventory.setItem(1, ItemStack(Items.SPECTRAL_ARROW))
        assertTrue(command.execute(brain).isSuccess)
        helper.getEntity(EntityTypes.SPECTRAL_ARROW).discard()
        assertTrue(brain.inventory.getItem(1).isEmpty)
        brain.inventory.setItem(1, ItemStack(Items.TIPPED_ARROW, 3))
        assertTrue(command.execute(brain).isSuccess)
        helper.getEntity(EntityTypes.ARROW).run {
            assertTrue(pickupItemStackOrigin.`is`(Items.TIPPED_ARROW))
            discard()
        }
        assertEquals(2, brain.inventory.getItem(1).count)
        assertEquals(1, brain.inventory.getItem(0).count)
        bow.damageValue = 3
        helper.assertUpgradeItem(bow, brain.getUpgrade(TurtleSide.LEFT)!!)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Bow_preserves_item(helper: GameTestHelper) = helper.immediate {
        val bow = ItemStack(Items.BOW)
        bow.damageValue = bow.maxDamage - 1
        bow.set(DataComponents.CUSTOM_NAME, Component.literal("Lasting bow"))
        val brain = helper.equipTool(bow)
        brain.inventory.setItem(0, ItemStack(Items.ARROW))
        val options = mutableMapOf("side" to "left", "power" to 1.0, "elevation" to 90.0)
        TurtleAPI(MetricsObserver.discard(), brain).use(ObjectArguments(options))
        options["elevation"] = -90.0 // The queued command must own a snapshot of the arguments.
        brain.update()
        helper.getEntity(EntityTypes.ARROW).run {
            assertEquals(3.0, deltaMovement.y, 0.1)
            discard()
        }
        helper.assertUpgradeItem(bow, brain.getUpgrade(TurtleSide.LEFT)!!)
        assertTrue(brain.inventory.getItem(0).isEmpty)
        assertTrue(TurtleEquipCommand(TurtleSide.LEFT).execute(brain).isSuccess)
        assertTrue(ItemStack.matches(bow, brain.inventory.getItem(0)))
    }

    @GameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Crossbow_use(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        val label = getComputerLabel()
        thenExecute {
            helper.equipTool(ItemStack(Items.CROSSBOW))
            helper.setBlock(pos.south(), Blocks.STONE)
            helper.setContainerItem(pos, 0, ItemStack(Items.BOW))
            helper.setContainerItem(pos, 1, ItemStack(Items.ARROW, 2))
            val block = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            block.computerID = 0
            block.label = label
            block.createServerComputer().turnOn()
        }
        thenComputerOk()
    }

    @GameTest(template = Structures.DEFAULT)
    fun Crossbow_load(helper: GameTestHelper) = helper.immediate {
        val brain = helper.equipTool(ItemStack(Items.CROSSBOW))
        val player = TurtlePlayer.get(brain).player()
        val command = TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT)
        brain.inventory.setItem(0, ItemStack(Items.ARROW, 12))
        brain.selectedSlot = 7
        for (wrong in listOf(ItemStack.EMPTY, ItemStack(Items.DIRT))) {
            brain.inventory.setItem(7, wrong)
            val result = command.execute(brain)
            assertFalse(result.isSuccess)
            assertNotNull(result.errorMessage)
            assertTrue(ItemStack.matches(wrong, brain.inventory.getItem(7)))
            assertFalse(player.isUsingItem)
            assertTrue(player.inventory.isEmpty)
        }

        brain.inventory.setItem(7, ItemStack(Items.SPECTRAL_ARROW, 3))
        assertTrue(command.execute(brain).isSuccess)
        helper.assertEntityNotPresent(EntityTypes.ARROW)
        helper.assertEntityNotPresent(EntityTypes.SPECTRAL_ARROW)
        assertEquals(12, brain.inventory.getItem(0).count)
        assertEquals(2, brain.getItemSnapshot(7).count)
        val loaded = brain.getUpgrade(TurtleSide.LEFT)!!.item.create()
        assertEquals(ChargedProjectiles.of(ItemStackTemplate(Items.SPECTRAL_ARROW)), loaded.get(DataComponents.CHARGED_PROJECTILES))
        assertFalse(player.isUsingItem)
        assertTrue(player.inventory.isEmpty)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Crossbow_fire(helper: GameTestHelper) = helper.immediate {
        val crossbow = ItemStack(Items.CROSSBOW)
        val brain = helper.equipTool(crossbow)
        val player = TurtlePlayer.get(brain).player()
        brain.inventory.setItem(0, ItemStack(Items.ARROW))
        brain.inventory.setItem(1, ItemStack(Items.FIREWORK_ROCKET, 4))
        assertTrue(TurtleToolCommand.use(InteractDirection.DOWN, null).execute(brain).isSuccess)
        assertTrue(brain.inventory.getItem(0).isEmpty)

        brain.selectedSlot = 1
        val options = TurtleUseOptions(Optional.empty(), Optional.of(30.0))
        assertTrue(TurtleToolCommand.use(InteractDirection.FORWARD, null, options).execute(brain).isSuccess)
        helper.getEntity(EntityTypes.ARROW).run {
            assertEquals(3.15, deltaMovement.length(), 0.1)
            assertEquals(1.575, deltaMovement.y, 0.1)
            assertTrue(deltaMovement.z > 2.5)
            discard()
        }
        helper.assertEntityNotPresent(EntityTypes.FIREWORK_ROCKET)
        assertEquals(4, brain.inventory.getItem(1).count)
        helper.assertUpgradeItem(crossbow, brain.getUpgrade(TurtleSide.LEFT)!!)
        assertFalse(player.isUsingItem)
        assertTrue(player.inventory.isEmpty)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Crossbow_preloaded(helper: GameTestHelper) = helper.immediate {
        val brain = helper.equipTool(ItemStack(Items.BOW))
        val api = TurtleAPI(MetricsObserver.discard(), brain)
        val crossbow = ItemStack(Items.CROSSBOW)
        crossbow.enchant(helper.level.registryAccess().getOrThrow(Enchantments.PIERCING), 2)
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(ItemStackTemplate(Items.SPECTRAL_ARROW)))
        brain.inventory.setItem(0, crossbow)
        assertTrue(TurtleEquipCommand(TurtleSide.RIGHT).execute(brain).isSuccess)
        assertTrue(brain.inventory.isEmpty)
        assertEquals(true, api.equippedRight!!["charged"])

        assertTrue(TurtleToolCommand.use(InteractDirection.UP, TurtleSide.RIGHT).execute(brain).isSuccess)
        helper.getEntity(EntityTypes.SPECTRAL_ARROW).run {
            assertEquals(2, pierceLevel.toInt())
            assertEquals(3.15, deltaMovement.y, 0.1)
            discard()
        }
        assertEquals(false, api.equippedRight!!["charged"])
        assertEquals(1, api.equippedRight!!["damage"])
    }

    @GameTest(template = Structures.DEFAULT)
    fun Crossbow_reequip(helper: GameTestHelper) = helper.immediate {
        val crossbow = ItemStack(Items.CROSSBOW)
        crossbow.damageValue = crossbow.maxDamage - 1
        crossbow.set(DataComponents.CUSTOM_NAME, Component.literal("Lasting crossbow"))
        val brain = helper.equipTool(crossbow)
        val api = TurtleAPI(MetricsObserver.discard(), brain)
        brain.inventory.setItem(0, ItemStack(Items.TIPPED_ARROW))
        val command = TurtleToolCommand.use(InteractDirection.FORWARD, null)
        assertTrue(command.execute(brain).isSuccess)
        assertEquals(true, api.equippedLeft!!["charged"])
        val loaded = brain.getUpgrade(TurtleSide.LEFT)!!.item.create()
        assertTrue(TurtleEquipCommand(TurtleSide.LEFT).execute(brain).isSuccess)
        assertNull(api.equippedLeft)
        assertTrue(ItemStack.matches(loaded, brain.inventory.getItem(0)))
        assertTrue(TurtleEquipCommand(TurtleSide.RIGHT).execute(brain).isSuccess)
        helper.assertUpgradeItem(loaded, brain.getUpgrade(TurtleSide.RIGHT)!!)
        assertTrue(brain.inventory.isEmpty)

        assertTrue(command.execute(brain).isSuccess)
        helper.getEntity(EntityTypes.ARROW).run {
            assertTrue(pickupItemStackOrigin.`is`(Items.TIPPED_ARROW))
            discard()
        }
        helper.assertUpgradeItem(crossbow, brain.getUpgrade(TurtleSide.RIGHT)!!)
        assertFalse(command.execute(brain).isSuccess)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Crossbow_multishot(helper: GameTestHelper) = helper.immediate {
        val crossbow = ItemStack(Items.CROSSBOW)
        crossbow.enchant(helper.level.registryAccess().getOrThrow(Enchantments.MULTISHOT), 1)
        val brain = helper.equipTool(crossbow)
        brain.inventory.setItem(0, ItemStack(Items.ARROW, 2))
        val command = TurtleToolCommand.use(InteractDirection.FORWARD, null)
        assertTrue(command.execute(brain).isSuccess)
        val loaded = brain.getUpgrade(TurtleSide.LEFT)!!.item.create()
        assertEquals(3, loaded.get(DataComponents.CHARGED_PROJECTILES)!!.size())
        assertEquals(1, brain.inventory.getItem(0).count)
        helper.assertEntityNotPresent(EntityTypes.ARROW)

        assertTrue(command.execute(brain).isSuccess)
        val arrows = helper.getEntities(EntityTypes.ARROW)
        assertEquals(3, arrows.size)
        assertTrue(arrows.all { it.deltaMovement.z > 2.9 })
        assertTrue(arrows.any { it.deltaMovement.x < -0.4 })
        assertTrue(arrows.any { it.deltaMovement.x > 0.4 })
        for (arrow in arrows) arrow.discard()
        assertEquals(1, brain.inventory.getItem(0).count)
        crossbow.damageValue = 3
        helper.assertUpgradeItem(crossbow, brain.getUpgrade(TurtleSide.LEFT)!!)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Crossbow_rockets(helper: GameTestHelper) = helper.immediate {
        val crossbow = ItemStack(Items.CROSSBOW)
        crossbow.enchant(helper.level.registryAccess().getOrThrow(Enchantments.QUICK_CHARGE), 3)
        val brain = helper.equipTool(crossbow)
        val rockets = ItemStack(Items.FIREWORK_ROCKET, 2)
        rockets.set(DataComponents.CUSTOM_NAME, Component.literal("Signal"))
        brain.inventory.setItem(0, rockets)
        val command = TurtleToolCommand.use(InteractDirection.DOWN, null)
        assertTrue(command.execute(brain).isSuccess)
        helper.assertEntityNotPresent(EntityTypes.FIREWORK_ROCKET)
        assertEquals(1, brain.inventory.getItem(0).count)

        assertTrue(command.execute(brain).isSuccess)
        helper.getEntity(EntityTypes.FIREWORK_ROCKET).run {
            assertTrue(isShotAtAngle)
            assertEquals("Signal", item.hoverName.string)
            assertEquals(-1.6, deltaMovement.y, 0.1)
            discard()
        }
        assertEquals(1, brain.inventory.getItem(0).count)
        crossbow.damageValue = 3
        helper.assertUpgradeItem(crossbow, brain.getUpgrade(TurtleSide.LEFT)!!)
    }

    /** Use a test-only tool whose component changes without any durability cost. */
    @GameTest(template = Structures.DEFAULT)
    fun Use_persists_tool_components(helper: GameTestHelper) = helper.immediate {
        val brain = helper.equipTool(ItemStack(Items.COMPASS))
        helper.setBlock(BlockPos(2, 2, 3), Blocks.LODESTONE)
        val result = TurtleToolCommand.use(InteractDirection.FORWARD, null).execute(brain)
        assertTrue(result.isSuccess, result.errorMessage)
        val compass = brain.getUpgrade(TurtleSide.LEFT)!!.item.create()
        assertEquals(brain.position.south(), compass.get(DataComponents.LODESTONE_TRACKER)!!.target().get().pos())
    }

    /** Transferring a non-wearing tool must neither duplicate it nor give the recipient a modified item. */
    @GameTest(template = Structures.DEFAULT)
    fun Use_transfers_tool(helper: GameTestHelper) = helper.immediate {
        val axe = ItemStack(Items.DIAMOND_AXE)
        axe.damageValue = axe.maxDamage - 1
        val brain = helper.equipTool(axe)
        helper.setBlock(BlockPos(2, 2, 4), Blocks.STONE)
        val frame = ItemFrame(helper.level, brain.position.south(), Direction.NORTH)
        assertTrue(helper.level.addFreshEntity(frame))
        val result = TurtleToolCommand.use(InteractDirection.FORWARD, null).execute(brain)
        assertTrue(result.isSuccess, result.errorMessage)
        assertNull(brain.getUpgrade(TurtleSide.LEFT))
        assertTrue(ItemStack.matches(axe, frame.item))
    }

    @GameTest(template = Structures.DEFAULT)
    fun Bow_cannot_attack(helper: GameTestHelper) = helper.immediate {
        val brain = helper.equipTool(ItemStack(Items.BOW))
        val cow = helper.spawnWithNoFreeWill(EntityTypes.COW, BlockPos(2, 2, 3))
        val health = cow.health
        assertFalse(TurtleToolCommand.attack(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain).isSuccess)
        assertEquals(health, cow.health)
        brain.setUpgrade(TurtleSide.RIGHT, TurtleUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.DIAMOND_SWORD))!!)
        assertTrue(TurtleToolCommand.attack(InteractDirection.FORWARD, null).execute(brain).isSuccess)
        assertTrue(cow.health < health)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Mace_melee(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.MACE, 6f)

    @GameTest(template = Structures.DEFAULT)
    fun Trident_melee(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.TRIDENT, 9f, canUse = true)

    @GameTest(template = Structures.DEFAULT)
    fun Copper_spear(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.COPPER_SPEAR, 2f, wear = 1, enchantedWear = null)

    @GameTest(template = Structures.DEFAULT)
    fun Iron_spear(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.IRON_SPEAR, 3f)

    @GameTest(template = Structures.DEFAULT)
    fun Golden_spear(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.GOLDEN_SPEAR, 1f)

    @GameTest(template = Structures.DEFAULT)
    fun Diamond_spear(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.DIAMOND_SPEAR, 4f)

    @GameTest(template = Structures.DEFAULT)
    fun Netherite_spear(helper: GameTestHelper) = helper.checkMeleeWeapon(Items.NETHERITE_SPEAR, 5f, enchantedWear = 0)

    /** A null enchanted wear means the turtle must reject the enchanted weapon entirely. */
    private fun GameTestHelper.checkMeleeWeapon(
        item: Item,
        damage: Float,
        wear: Int = 0,
        enchantedWear: Int? = 1,
        canUse: Boolean = false,
    ) = immediate {
        val pos = BlockPos(2, 2, 1)
        val weapon = ItemStack(item)
        val brain = equipTool(weapon, pos)
        val attack = TurtleToolCommand.attack(InteractDirection.FORWARD, null)

        // Even always-breakable blocks and an empty item frame require the corresponding verb.
        setBlock(pos.below(), Blocks.OAK_LEAVES)
        assertFalse(TurtleToolCommand.dig(InteractDirection.DOWN, TurtleSide.LEFT).execute(brain).isSuccess)
        assertBlockPresent(Blocks.OAK_LEAVES, pos.below())
        setBlock(pos.south(2), Blocks.STONE)
        val frame = ItemFrame(level, brain.position.south(), Direction.NORTH)
        assertTrue(level.addFreshEntity(frame))
        if (!canUse) {
            assertFalse(TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain).isSuccess)
            assertTrue(frame.item.isEmpty)
        }
        frame.discard()
        setBlock(pos.south(2), Blocks.AIR)
        assertUpgradeItem(weapon, brain.getUpgrade(TurtleSide.LEFT)!!)

        // Within a player's spear range, beyond a turtle's normal 1.5-block ray.
        val distant = spawnWithNoFreeWill(EntityTypes.COW, pos.south(3))
        assertFalse(attack.execute(brain).isSuccess)
        distant.discard()

        fun hit(expectedWear: Int) {
            val cow = spawnWithNoFreeWill(EntityTypes.COW, pos.south())
            val health = cow.health
            // A cached player with fall distance must still do an ordinary mace hit.
            if (item == Items.MACE) TurtlePlayer.get(brain).player().fallDistance = 8.0
            assertTrue(attack.execute(brain).isSuccess)
            assertEquals(damage, health - cow.health)
            cow.discard()
            val expected = weapon.copy()
            expected.damageValue = expectedWear
            assertUpgradeItem(expected, brain.getUpgrade(TurtleSide.LEFT)!!)
        }

        hit(wear)
        weapon.enchant(level.registryAccess().getOrThrow(Enchantments.MENDING), 1)
        brain.inventory.setItem(0, weapon.copy())
        val equip = TurtleEquipCommand(TurtleSide.LEFT).execute(brain)
        if (enchantedWear == null) {
            assertFalse(equip.isSuccess)
            assertTrue(ItemStack.matches(weapon, brain.inventory.getItem(0)))
        } else {
            assertTrue(equip.isSuccess)
            hit(enchantedWear)
        }
        assertEntityNotPresent(EntityTypes.TRIDENT)

        val worn = ItemStack(item)
        worn.damageValue = 1
        val acceptsWorn = TurtleUpgrades.instance().get(level.registryAccess(), worn) != null
        assertEquals(item != Items.NETHERITE_SPEAR, acceptsWorn, "Equipping a damaged $item")
    }

    @GameTest(template = Structures.DEFAULT)
    fun Use_only_tools(helper: GameTestHelper) = helper.immediate {
        val cow = helper.spawnWithNoFreeWill(EntityTypes.COW, BlockPos(2, 2, 3))
        val health = cow.health
        val below = BlockPos(2, 1, 2)
        helper.setBlock(below, Blocks.OAK_LEAVES)
        for (item in listOf(Items.BOW, Items.CROSSBOW)) {
            val brain = helper.equipTool(ItemStack(item))
            assertFalse(TurtleToolCommand.attack(InteractDirection.FORWARD, null).execute(brain).isSuccess, "$item attacked")
            assertFalse(TurtleToolCommand.dig(InteractDirection.DOWN, null).execute(brain).isSuccess, "$item dug")
            assertEquals(health, cow.health)
            helper.assertBlockPresent(Blocks.OAK_LEAVES, below)
        }
    }

    @GameTest(template = Structures.DEFAULT)
    fun Shears_equipped(helper: GameTestHelper) = helper.immediate {
        val shears = ItemStack(Items.SHEARS)
        val brain = helper.equipTool(shears)
        val sheep = helper.spawnWithNoFreeWill(EntityTypes.SHEEP, BlockPos(2, 2, 3))
        sheep.color = DyeColor.BLUE
        val health = sheep.health
        assertFalse(TurtleToolCommand.attack(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain).isSuccess)
        assertEquals(health, sheep.health)
        val aim = TurtleUseOptions(Optional.empty(), Optional.of(0.0))
        assertFalse(TurtleToolCommand.use(InteractDirection.FORWARD, null, aim).execute(brain).isSuccess)
        assertFalse(sheep.isSheared)

        brain.selectedSlot = 5
        assertTrue(TurtleToolCommand.use(InteractDirection.FORWARD, null).execute(brain).isSuccess)
        assertTrue(sheep.isSheared)
        val wool = brain.inventory.getItem(5)
        assertTrue(wool.`is`(Items.WOOL.blue))
        assertTrue(wool.count in 1..3)
        helper.assertEntityNotPresent(EntityTypes.ITEM)
        helper.assertUpgradeItem(shears, brain.getUpgrade(TurtleSide.LEFT)!!)

        shears.enchant(helper.level.registryAccess().getOrThrow(Enchantments.MENDING), 1)
        brain.setUpgrade(TurtleSide.LEFT, TurtleUpgrades.instance().get(helper.level.registryAccess(), shears)!!)
        sheep.isSheared = false
        assertTrue(TurtleToolCommand.use(InteractDirection.FORWARD, TurtleSide.LEFT).execute(brain).isSuccess)
        assertTrue(sheep.isSheared)
        shears.damageValue = 1
        helper.assertUpgradeItem(shears, brain.getUpgrade(TurtleSide.LEFT)!!)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Shears_dig(helper: GameTestHelper) = helper.immediate {
        val shears = ItemStack(Items.SHEARS)
        shears.enchant(helper.level.registryAccess().getOrThrow(Enchantments.MENDING), 1)
        val brain = helper.equipTool(shears)
        val dig = TurtleToolCommand.dig(InteractDirection.FORWARD, TurtleSide.LEFT)
        val target = BlockPos(2, 2, 3)
        helper.setBlock(target, Blocks.STONE)
        assertFalse(dig.execute(brain).isSuccess)
        helper.assertBlockPresent(Blocks.STONE, target)
        helper.assertUpgradeItem(shears, brain.getUpgrade(TurtleSide.LEFT)!!)

        helper.setBlock(target.south(), Blocks.STONE)
        val harvestable = listOf(
            Blocks.OAK_LEAVES.defaultBlockState(),
            Blocks.WOOL.white.defaultBlockState(),
            Blocks.VINE.defaultBlockState().setValue(BlockStateProperties.SOUTH, true),
        )
        for (state in harvestable) {
            helper.setBlock(target, state)
            assertTrue(helper.getBlockState(target).`is`(ComputerCraftTags.Blocks.TURTLE_SHEARS_BREAKABLE), "$state missing from shears tag")
            assertTrue(dig.execute(brain).isSuccess, "Cannot dig $state")
            helper.assertBlockPresent(Blocks.AIR, target)
            shears.damageValue++
            helper.assertUpgradeItem(shears, brain.getUpgrade(TurtleSide.LEFT)!!)
        }
        helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Items.OAK_LEAVES), ItemStack(Items.WOOL.white), ItemStack(Items.VINE)))
    }

    @GameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Detect_entity(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 1, 1)
        val label = getComputerLabel()
        thenExecute {
            helper.spawnWithNoFreeWill(EntityTypes.COW, pos.south(3))
            helper.setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
            val block = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            block.direction = Direction.SOUTH
            block.computerID = 0
            block.label = label
            block.createServerComputer().turnOn()
        }
        thenComputerOk()
    }

    private fun GameTestHelper.detectionTurtle(pos: BlockPos): TurtleAPI {
        setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
        val block = getBlockEntity(pos, TurtleBlockEntity::class.java)
        block.direction = Direction.SOUTH
        return TurtleAPI(MetricsObserver.discard(), block.access as TurtleAccessInternal)
    }

    private fun Array<out Any?>.assertDetected(name: String, distance: Double, isPlayer: Boolean = false, tamed: Boolean = false) {
        assertEquals(2, size, "Expected true and entity details for $name")
        assertEquals(true, this[0])
        val details = this[1] as Map<*, *>
        assertEquals(setOf("name", "distance", "isPlayer", "tamed"), details.keys)
        assertEquals("minecraft:$name", details["name"])
        assertEquals(distance, details["distance"] as Double, 1e-6)
        assertEquals(isPlayer, details["isPlayer"])
        assertEquals(tamed, details["tamed"])
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_nearest(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 1)
        val api = helper.detectionTurtle(pos)
        helper.spawnWithNoFreeWill(EntityTypes.COW, pos.south(3))
        helper.spawnWithNoFreeWill(EntityTypes.SHEEP, pos.south().east()) // Inside the search box but off the ray.
        val pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, pos.south())
        api.detectEntity(ObjectArguments(4)).assertDetected("pig", 0.07)
        pig.health = 0f
        api.detectEntity(ObjectArguments(4)).assertDetected("cow", 2.07)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_obstruction(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 1)
        val api = helper.detectionTurtle(pos)
        helper.spawnWithNoFreeWill(EntityTypes.COW, pos.south(2))
        helper.setBlock(pos.south(), Blocks.STONE)
        api.detectEntity(ObjectArguments()).assertArrayEquals(false)
        helper.setBlock(pos.south(), Blocks.OAK_TRAPDOOR) // A closed bottom trapdoor lies below the ray.
        api.detectEntity(ObjectArguments()).assertDetected("cow", 1.07)
        helper.setBlock(pos.south(), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true))
        api.detectEntity(ObjectArguments()).assertArrayEquals(false)
        helper.setBlock(pos.south(), Blocks.WATER)
        api.detectEntity(ObjectArguments()).assertDetected("cow", 1.07)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_range(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 1)
        val api = helper.detectionTurtle(pos)
        val cow = helper.spawnWithNoFreeWill(EntityTypes.COW, pos.south(2))
        // Put the near face of the hitbox exactly 1.5 blocks from the attack origin.
        val origin = helper.absolutePos(pos).z + 0.98
        cow.setPos(cow.x, cow.y, origin + 1.5 + cow.bbWidth / 2 + cow.pickRadius)
        api.detectEntity(ObjectArguments(Math.nextDown(1.5))).assertArrayEquals(false)
        api.detectEntity(ObjectArguments()).assertDetected("cow", 1.5)
        cow.setPos(cow.x, cow.y, cow.z + 0.0000005)
        api.detectEntity(ObjectArguments()).assertArrayEquals(false)
        api.detectEntity(ObjectArguments(1.51)).assertDetected("cow", 1.5000005)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_vertical(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 2)
        val api = helper.detectionTurtle(pos)
        helper.spawnWithNoFreeWill(EntityTypes.COW, pos.above())
        helper.spawnWithNoFreeWill(EntityTypes.PIG, pos.below())
        api.detectEntity(ObjectArguments()).assertArrayEquals(false)
        api.detectEntityUp(ObjectArguments(0.01)).assertArrayEquals(false)
        api.detectEntityUp(ObjectArguments()).assertDetected("cow", 0.02)
        api.detectEntityDown(ObjectArguments(0.1)).assertArrayEquals(false)
        api.detectEntityDown(ObjectArguments()).assertDetected("pig", 0.12)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_player(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 2)
        val api = helper.detectionTurtle(pos)
        val player = helper.makeMockPlayer(GameType.SURVIVAL)
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(pos.south())))
        assertTrue(helper.level.addFreshEntity(player))
        try {
            api.detectEntity(ObjectArguments()).assertDetected("player", 0.22, isPlayer = true)
        } finally {
            player.discard()
        }
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_wolf(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 2)
        val api = helper.detectionTurtle(pos)
        val wolf = helper.spawnWithNoFreeWill(EntityTypes.WOLF, pos.south())
        api.detectEntity(ObjectArguments()).assertDetected("wolf", 0.22)
        wolf.tame(helper.makeMockPlayer(GameType.SURVIVAL))
        api.detectEntity(ObjectArguments()).assertDetected("wolf", 0.22, tamed = true)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_ignores_items(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 2, 1)
        val api = helper.detectionTurtle(pos)
        val item = helper.spawnItem(Items.APPLE, Vec3.atCenterOf(pos.south()).add(0.0, -0.125, 0.0))
        assertTrue(item.boundingBox.contains(Vec3.atCenterOf(helper.absolutePos(pos.south()))))
        api.detectEntity(ObjectArguments()).assertArrayEquals(false)
        helper.spawnWithNoFreeWill(EntityTypes.COW, pos.south(2))
        api.detectEntity(ObjectArguments()).assertDetected("cow", 1.07)
    }

    @GameTest(template = Structures.DEFAULT)
    fun Detect_entity_unloaded_boundary(helper: GameTestHelper) = helper.sequence {
        // Keep the test away from forced GameTest chunks, above the Nether ceiling.
        val level = checkNotNull(helper.level.server.getLevel(Level.NETHER))
        val chunk = ChunkPos.containing(helper.absolutePos(BlockPos.ZERO).offset(2_000_000, 0, 2_000_000))
        val pos = BlockPos(chunk.minBlockX + 8, 160, chunk.minBlockZ + 8)
        // Generate just the source chunk synchronously. The test server can run hundreds of ticks during generation.
        thenExecute { level.getChunk(chunk.x, chunk.z) }
        // A synchronous block lookup can finish before the server starts tracking entities in this chunk.
        thenWaitUntil {
            level.chunkSource.addTicketWithRadius(TicketType.PLAYER_SPAWN, chunk, 0)
            if (!level.areEntitiesLoaded(chunk.pack())) abort("Waiting for the source chunk's entities")
        }
        thenExecute {
            val cow = checkNotNull(EntityTypes.COW.create(level, EntitySpawnReason.COMMAND))
            try {
                level.setBlockAndUpdate(pos, ModRegistry.Blocks.TURTLE_NORMAL.get().defaultBlockState())
                val block = level.getBlockEntity(pos) as TurtleBlockEntity
                block.direction = Direction.SOUTH
                val api = TurtleAPI(MetricsObserver.discard(), block.access as TurtleAccessInternal)
                assertNull(level.chunkSource.getChunkNow(chunk.x, chunk.z + 1))
                api.detectEntity(ObjectArguments(16)).assertArrayEquals(false)
                assertNull(level.chunkSource.getChunkNow(chunk.x, chunk.z + 1))

                cow.setPos(Vec3.atBottomCenterOf(pos.south(3)))
                assertTrue(level.addFreshEntity(cow))
                assertSame(cow, level.getEntity(cow.id))
                api.detectEntity(ObjectArguments(16)).assertDetected("cow", 2.07)
                assertNull(level.chunkSource.getChunkNow(chunk.x, chunk.z + 1))

                // The air above the Nether roof gives us an unobstructed ray at the maximum range.
                cow.setPos(Vec3.atCenterOf(pos).add(0.0, 0.48 + 16, 0.0))
                api.detectEntityUp(ObjectArguments(15.99)).assertArrayEquals(false)
                api.detectEntityUp(ObjectArguments(16)).assertDetected("cow", 16.0)
            } finally {
                cow.discard()
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
                level.chunkSource.removeTicketWithRadius(TicketType.PLAYER_SPAWN, chunk, 0)
            }
        }
    }

    /**
     * Checks `place` falls back to the selected item's right-click action when the item cannot be placed as a block.
     */
    @GameTest
    fun Place_falls_back_to_use(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await().assertArrayEquals(true, message = "Used ender pearl")
            assertEquals(0, turtle.getItemCount(Optional.of(1)), "Ender pearl was consumed")
        }
        thenExecute { helper.assertEntityPresent(EntityTypes.ENDER_PEARL) }
    }

    /**
     * Checks turtles break cables in two parts.
     */
    @GameTest
    fun Break_cable(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty()).await() }
        thenExecute {
            helper.assertBlockIs(BlockPos(2, 1, 3)) {
                it.block == ModRegistry.Blocks.CABLE.get() && !it.getValue(CableBlock.CABLE) && it.getValue(CableBlock.MODEM) == CableModemVariant.DownOff
            }

            helper.assertContainerExactly(BlockPos(2, 1, 2), listOf(ItemStack(ModRegistry.Items.CABLE.get())))
        }
        thenOnComputer { turtle.dig(Optional.empty()).await().assertArrayEquals(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 3))

            helper.assertContainerExactly(
                BlockPos(2, 1, 2),
                listOf(
                    ItemStack(ModRegistry.Items.CABLE.get()),
                    ItemStack(ModRegistry.Items.WIRED_MODEM.get()),
                ),
            )
        }
    }

    /**
     * Digging using a pickaxe with `{"consumesDurability": "always"}`, consumes durability.
     */
    @GameTest
    fun Dig_consume_durability(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty()).await() }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 3))
            helper.assertContainerExactly(BlockPos(2, 1, 2), listOf(ItemStack(Items.COBBLESTONE)))

            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java).access
            assertEquals(
                helper.level.registryAccess().getOrThrow(WOODEN_PICKAXE).value(),
                turtle.getUpgrade(TurtleSide.LEFT)?.upgrade,
                "Upgrade is a wooden pickaxe",
            )

            val item = ItemStack(Items.WOODEN_PICKAXE)
            item.damageValue = 1
            helper.assertUpgradeItem(item, turtle.getUpgrade(TurtleSide.LEFT)!!)
        }
    }

    /**
     * Digging using a pickaxe with `{"consumesDurability": "always"}` and no durability removes the tool.
     */
    @GameTest
    fun Dig_breaks_tool(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty()).await() }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 3))
            helper.assertContainerExactly(BlockPos(2, 1, 2), listOf(ItemStack(Items.COBBLESTONE)))

            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java).access
            val upgrade = turtle.getUpgrade(TurtleSide.LEFT)
            assertEquals(null, upgrade, "Upgrade broke")

            helper.assertUpgradeItem(
                ItemStack(Items.WOODEN_PICKAXE),
                UpgradeData.ofDefault(helper.level.registryAccess().getOrThrow(WOODEN_PICKAXE)),
            )
        }
    }

    /**
     * Digging using a silk-touch enchanted pickaxe with `{"consumesDurability": "when_enchanted"}`, consumes durability
     * uses silk touch.
     */
    @GameTest
    fun Dig_enchanted_consume_durability(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty()).await() }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 3))
            helper.assertContainerExactly(BlockPos(2, 1, 2), listOf(ItemStack(Items.STONE)))

            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java).access
            assertEquals(
                helper.level.registryAccess().lookupOrThrow(ITurtleUpgrade.REGISTRY)
                    .getValue(Identifier.fromNamespaceAndPath("cctest", "stone_pickaxe")),
                turtle.getUpgrade(TurtleSide.LEFT)?.upgrade,
                "Upgrade is a stone pickaxe",
            )

            val item = ItemStack(Items.STONE_PICKAXE)
            item.damageValue = 1
            item.enchant(
                helper.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.SILK_TOUCH),
                1,
            )

            helper.assertUpgradeItem(item, turtle.getUpgrade(TurtleSide.LEFT)!!)
        }
    }

    private fun GameTestHelper.assertUpgradeItem(expected: ItemStack, upgrade: UpgradeHandle<ITurtleUpgrade>) {
        if (!expected.matches(upgrade.item)) {
            fail("Invalid upgrade item\n Expected => ${expected.componentsPatch}\n    Actual => ${upgrade.item.components}")
        }
    }

    /**
     * Checks turtles can place monitors
     *
     * @see [#691](https://github.com/cc-tweaked/CC-Tweaked/issues/691)
     */
    @GameTest
    fun Place_monitor(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Block was placed")
        }
        thenIdle(1)
        thenExecute { helper.assertBlockHas(BlockPos(1, 1, 3), MonitorBlock.STATE, MonitorEdgeState.LR) }
    }

    /**
     * Checks turtles can place into composters. These are non-typical inventories, so
     * worth testing.
     */
    @GameTest
    fun Use_composters(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.dropDown(Optional.empty()).await()
                .assertArrayEquals(true, message = "Item was dropped")
            assertEquals(63, turtle.getItemCount(Optional.of(1)), "Only dropped one item")
        }
    }

    /**
     * Checks turtles can be cleaned in cauldrons.
     */
    @GameTest
    fun Cleaned_with_cauldrons(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            val details = getTurtleItemDetail(1, true)
            turtle.place(ObjectArguments()).await()
                .assertArrayEquals(true, message = "Used item on cauldron")
            val newDetails = getTurtleItemDetail(1, true)

            assertEquals("computercraft:turtle_normal", newDetails["name"], "Still a turtle")
            assertNotEquals(details["nbt"], newDetails["nbt"], "Colour should have changed")
        }
    }

    /**
     * Checks turtles can use [VanillaDetailRegistries.ITEM_STACK] by getting details for a printed page.
     */
    @GameTest
    fun Item_detail_provider(helper: GameTestHelper) = helper.sequence {
        // Register a dummy provider for printout items
        thenExecute {
            VanillaDetailRegistries.ITEM_STACK.addProvider(
                object :
                    ComponentDetailProvider<PrintoutData>("printout", ModRegistry.DataComponents.PRINTOUT.get()) {
                    override fun provideComponentDetails(data: MutableMap<in String, Any>, registries: HolderLookup.Provider, component: PrintoutData) {
                        data["pages"] = component.pages()
                    }
                },
            )
        }
        thenOnComputer {
            val details = getTurtleItemDetail(detailed = true)
            assertEquals(mapOf("pages" to 1), details["printout"]) {
                "Printout information is returned (whole map is $details)"
            }
        }
    }

    /**
     * Robots resist all explosions.
     */
    @GameTest
    fun Resists_explosions(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val pos = helper.absolutePos(BlockPos(2, 1, 2))
            val tnt = PrimedTnt(helper.level, pos.x + 0.5, pos.y + 1.0, pos.z + 0.5, null)
            tnt.fuse = 1
            helper.level.addFreshEntity(tnt)
        }
        thenWaitUntil { helper.assertEntityNotPresent(EntityTypes.TNT) }
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 2))
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 1))
        }
    }

    /**
     * Robots resist mob explosions.
     */
    @GameTest
    fun Resists_entity_explosions(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.getEntity(EntityTypes.CREEPER).ignite() }
        thenWaitUntil { helper.assertEntityNotPresent(EntityTypes.CREEPER) }
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 2))
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 1))
        }
    }

    /**
     * Test calling `turtle.drop` into an inventory.
     */
    @GameTest
    fun Drop_into_chest(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 1, 2)
        val chest = BlockPos(2, 1, 3)

        thenOnComputer {
            turtle.drop(Optional.of(32)).await()
                .assertArrayEquals(true, message = "Could not drop items")
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack(Blocks.DIRT, 32), ItemStack.EMPTY, ItemStack(Blocks.DIRT, 32)))
            helper.assertContainerExactly(chest, listOf(ItemStack(Blocks.DIRT, 48)))
        }
    }

    /**
     * Test calling `turtle.drop` into an entity with an inventory
     */
    @GameTest
    fun Drop_into_entity(helper: GameTestHelper) = helper.sequence {
        // When running /test runthis, the previous items pop from the chest. Remove them first!
        thenExecute { for (it in helper.getEntities(EntityTypes.ITEM)) it.discard() }

        thenOnComputer {
            turtle.drop(Optional.of(32)).await()
                .assertArrayEquals(true, message = "Could not drop items")
        }
        thenExecute {
            helper.assertContainerExactly(BlockPos(2, 1, 2), listOf(ItemStack(Blocks.DIRT, 32)))
            helper.assertContainerExactly(helper.getEntity(EntityTypes.CHEST_MINECART), listOf(ItemStack(Blocks.DIRT, 48)))
            helper.assertEntityNotPresent(EntityTypes.ITEM)
        }
    }

    /**
     * Test calling `turtle.refuel` on solid fuels (coal, blaze powder)
     */
    @GameTest
    fun Refuel_basic(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 1, 2)

        // Test refueling from slot 1 with no limit.
        thenOnComputer {
            assertEquals(100_000, turtle.getFuelLimit())
            assertEquals(0, turtle.fuelLevel)
            turtle.refuel(Optional.empty()).await().assertArrayEquals(true)
            assertEquals(160, turtle.fuelLevel)
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack.EMPTY, ItemStack(Items.BLAZE_ROD, 2)))
        }

        // Test refueling from slot 2 with a limit.
        thenOnComputer {
            turtle.select(2)
            turtle.refuel(Optional.of(1)).await().assertArrayEquals(true)
            assertEquals(280, turtle.fuelLevel)
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack.EMPTY, ItemStack(Items.BLAZE_ROD, 1)))
        }
    }

    /**
     * Test calling `turtle.refuel` on non-fuels
     */
    @GameTest
    fun Refuel_fail(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 1, 2)

        thenOnComputer {
            assertEquals(0, turtle.fuelLevel)
            turtle.refuel(Optional.empty()).await().assertArrayEquals(false, "Items not combustible")
            assertEquals(0, turtle.fuelLevel)
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack(Items.DIRT, 32)))
        }
    }

    /**
     * Test calling `turtle.refuel` with a bucket of lava
     */
    @GameTest
    fun Refuel_container(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 1, 2)

        // Test refueling from slot 1 with no limit.
        thenOnComputer {
            assertEquals(0, turtle.fuelLevel)
            turtle.refuel(Optional.empty()).await().assertArrayEquals(true)
            assertEquals(1000, turtle.fuelLevel)
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack(Items.BUCKET)))
        }
    }

    /**
     * Test moving a turtle forwards preserves the turtle's inventory.
     *
     * @see [#1276](https://github.com/cc-tweaked/CC-Tweaked/pull/1276)
     */
    @GameTest
    fun Move_preserves_state(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().await().assertArrayEquals(true, message = "Turtle moved forward") }
        thenExecute {
            helper.assertContainerExactly(BlockPos(2, 1, 3), listOf(ItemStack(Items.DIRT, 32)))

            val turtle = helper.getBlockEntity(BlockPos(2, 1, 3), TurtleBlockEntity::class.java)
            assertEquals(1, turtle.computerID)
            assertEquals("turtle_test.move_preserves_state", turtle.label)
            assertEquals(79, turtle.access.fuelLevel)

            helper.assertEntityNotPresent(EntityTypes.ITEM)
        }
    }

    /**
     * Test turtles are not obstructed by plants and instead replace them.
     */
    @GameTest
    fun Move_replace(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().await().assertArrayEquals(true, message = "Turtle moved forward") }
        thenExecute { helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 3)) }
    }

    /**
     * Test turtles become waterlogged when moving through liquid.
     */
    @GameTest
    fun Move_water(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().await().assertArrayEquals(true, message = "Turtle moved forward") }
        thenExecute {
            // Assert we're waterlogged.
            helper.assertBlockHas(BlockPos(2, 1, 2), WaterloggableHelpers.WATERLOGGED, true)
        }
        thenOnComputer { turtle.forward().await().assertArrayEquals(true, message = "Turtle moved forward") }
        thenExecute {
            // Assert we're no longer waterlogged and we've left a source block.
            helper.assertBlockIs(BlockPos(2, 1, 2)) { it.block == Blocks.WATER && it.fluidState.isSource }
            helper.assertBlockHas(BlockPos(2, 1, 3), WaterloggableHelpers.WATERLOGGED, false)
        }
    }

    /**
     * Test turtles can't move through solid blocks.
     */
    @GameTest
    fun Move_obstruct(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().await().assertArrayEquals(false, "Movement obstructed") }
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 2))
            helper.assertBlockPresent(Blocks.DIRT, BlockPos(2, 1, 3))
        }
    }

    /**
     * Test turtles can push entities.
     */
    @GameTest
    fun Move_push_entity(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.up().await().assertArrayEquals(true) }
        thenIdle(9)
        thenExecute {
            // The turtle has moved up
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 2))

            // As has the villager
            val pos = BlockPos(2, 3, 2)
            helper.assertEntityPresent(EntityTypes.VILLAGER, pos)

            val villager = helper.getEntity(EntityTypes.VILLAGER)
            val expectedY = helper.absolutePos(pos).y - 0.125
            if (villager.y < expectedY) helper.abort("Expected villager at y>=$expectedY, but at ${villager.y}", pos)
        }
    }

    /**
     * Test a turtle can attack an entity and capture its drops.
     */
    @GameTest
    fun Attack_entity(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 1, 2)
        thenOnComputer {
            turtle.attack(Optional.empty()).await().assertArrayEquals(true, message = "Attacked entity")
        }
        thenExecute {
            helper.assertEntityNotPresent(EntityTypes.SHEEP)
            val count = helper.getBlockEntity(turtlePos, TurtleBlockEntity::class.java)
                .countItem(Items.WOOL.white)
            if (count == 0) helper.abort("Expected turtle to have white wool", turtlePos)
        }
    }

    /**
     * Test a robot survives an explosion while performing an action.
     *
     * @see [#585](https://github.com/cc-tweaked/CC-Tweaked/issues/585)
     */
    @GameTest
    fun Attack_entity_destroy(helper: GameTestHelper) = helper.sequence {
        thenStartComputer { turtle.attack(Optional.empty()) }
        thenWaitUntil {
            helper.assertEntityNotPresent(EntityTypes.END_CRYSTAL)
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 2))
        }
    }

    /**
     * Ensure a turtle never sees itself as a peripheral.
     *
     * @see <https://github.com/dan200/ComputerCraft/issues/131>
     */
    @GameTest
    fun No_ghost_peripheral(helper: GameTestHelper) = helper.sequence {
        val events = mutableListOf<String>()
        thenOnComputer {
            for (i in 0 until 3) {
                if ((i % 2) == 0) turtle.up() else turtle.down()

                do {
                    val event = pullEvent()[0] as String
                    events.add(event)
                } while (event != "turtle_response")
            }
        }
    }

    /**
     * Ensure a turtle attaches and detaches peripherals as it moves.
     */
    @GameTest
    fun Peripheral_change(helper: GameTestHelper) = helper.sequence {
        val testInfo = (helper as GameTestHelperAccessor).testInfo as GameTestInfoAccessor

        val events = CopyOnWriteArrayList<Pair<String, String>>()
        var running = false
        thenStartComputer("listen") {
            running = true
            while (true) {
                val event = pullEvent()
                TestHooks.LOG.info("[{}] Got event {} at tick {}", testInfo, event[0], testInfo.`computercraft$getTick`())
                if (event[0] == "peripheral" || event[0] == "peripheral_detach") {
                    events.add((event[0] as String) to (event[1] as String))
                }
            }
        }
        thenOnComputer("turtle") {
            while (!running) sleep(10.milliseconds)

            turtle.forward().await().assertArrayEquals(true, message = "Moved turtle forward")
            turtle.back().await().assertArrayEquals(true, message = "Moved turtle forward")
            TestHooks.LOG.info("[{}] Finished turtle at {}", testInfo, testInfo.`computercraft$getTick`())
        }
        thenWaitUntil {
            val expected = listOf(
                "peripheral_detach" to "right",
                "peripheral" to "right",
            )

            if (events != expected) helper.fail("Expected $expected, but received $events")
        }
    }

    /**
     * Loads a structure created on an older version of the game, and checks that data fixers have been applied.
     */
    @GameTest
    fun Data_fixers(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val overlay = Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "trans_flag")
            val pickaxeUpgrade = UpgradeData.ofDefault(
                helper.level.registryAccess().getOrThrow(id(Identifier.withDefaultNamespace("diamond_pickaxe"))),
            )

            val shulkerUpgrade = UpgradeData.of(
                helper.level.registryAccess()
                    .getOrThrow(id(Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "shulker"))),
                DataComponentUtil.createTemplate(Items.SHULKER_BOX, DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIRT)))),
                DataComponentPatch.EMPTY,
            )

            val turtleBe = helper.getBlockEntity(BlockPos(1, 1, 1), TurtleBlockEntity::class.java)
            assertEquals(overlay, turtleBe.overlay)
            assertEquals(pickaxeUpgrade, UpgradeData.of(turtleBe.access.getUpgrade(TurtleSide.LEFT)!!))
            assertEquals(shulkerUpgrade, UpgradeData.of(turtleBe.access.getUpgrade(TurtleSide.RIGHT)!!))

            val turtleItem = turtleBe.getItem(0)
            assertEquals(overlay, TurtleItem.getOverlay(turtleItem))
            assertEquals(pickaxeUpgrade, TurtleItem.getUpgradeWithData(turtleItem, TurtleSide.LEFT))
            assertEquals(shulkerUpgrade, TurtleItem.getUpgradeWithData(turtleItem, TurtleSide.RIGHT))

            val owner = (turtleBe.access as TurtleBrain).owningPlayer
            assertEquals(GameProfile(UUID.fromString("01986ee6-ca3c-3b64-bdcd-02039da5963f"), "Player436"), owner)
        }
    }

    /**
     * `turtle.suck` only pulls for the current side.
     */
    @GameTest
    fun Sided_suck(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.suckUp(Optional.empty()).await().assertArrayEquals(true)
            turtle.getItemDetail(context, Optional.empty(), Optional.empty()).await().assertArrayEquals(
                mapOf("name" to "minecraft:iron_ingot", "count" to 8),
            )

            turtle.suckUp(Optional.empty()).await().assertArrayEquals(false, "No items to take")
        }
    }

    /**
     * `turtle.drop` only inserts for the current side.
     */
    @GameTest
    fun Sided_drop(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.dropDown(Optional.empty()).await().assertArrayEquals(true)
            turtle.getItemDetail(context, Optional.empty(), Optional.empty()).await().assertArrayEquals(
                mapOf("name" to "minecraft:coal", "count" to 8),
            )

            turtle.dropDown(Optional.empty()).await().assertArrayEquals(false, "No space for items")
        }
    }

    /**
     * `turtle.craft` works as expected
     */
    @GameTest
    fun Craft(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            callPeripheral("left", "craft", 1).assertArrayEquals(true)
        }
        thenExecute {
            helper.assertContainerExactly(
                BlockPos(2, 1, 2),
                listOf(
                    ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND_PICKAXE),
                    ItemStack.EMPTY, ItemStack(Items.STICK), ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack(Items.STICK), ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ),
            )
        }
    }

    /**
     * `turtle.craft` works on shapeless recipes
     *
     * @see [#2094](https://github.com/cc-tweaked/CC-Tweaked/issues/2094)
     */
    @GameTest
    fun Craft_shapeless(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java)
            assertTrue(TurtleCraftCommand(64).execute(turtle.access).isSuccess, "Crafting succeeded")

            helper.assertContainerExactly(
                BlockPos(2, 1, 2),
                listOf(
                    ItemStack(Items.ENDER_EYE, 1), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ),
            )
        }
    }

    /**
     * `turtle.craft` leaves a remainder
     *
     * @see [#2007](https://github.com/cc-tweaked/CC-Tweaked/issues/2007)
     */
    @GameTest
    fun Craft_remainder(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java)
            assertTrue(TurtleCraftCommand(1).execute(turtle.access).isSuccess, "Crafting succeeded")

            val turtleStack = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())

            helper.assertContainerExactly(
                BlockPos(2, 1, 2),
                listOf(
                    turtleStack, ItemStack(Items.WET_SPONGE), ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ),
            )
        }
    }

    /**
     * Test that turtles attempt crafts in all four corners.
     *
     * @see [#1918](https://github.com/cc-tweaked/CC-Tweaked/issues/1918)
     */
    @GameTest
    fun Craft_offset(helper: GameTestHelper) = helper.sequence {
        for (offset in listOf(0, 1, 4, 5)) {
            thenExecute {
                val turtlePos = BlockPos(2, 1, 2)
                val turtle = helper.getBlockEntity(turtlePos, TurtleBlockEntity::class.java)

                // Set up turtle inventory
                turtle.clearContent()
                turtle.setItem(offset + 0, ItemStack(Items.COBBLESTONE))
                turtle.setItem(offset + 1, ItemStack(Items.COBBLESTONE))
                turtle.setItem(offset + 2, ItemStack(Items.COBBLESTONE))
                turtle.setItem(offset + 5, ItemStack(Items.STICK))
                turtle.setItem(offset + 9, ItemStack(Items.STICK))

                // Try to craft
                assertTrue(TurtleCraftCommand(1).execute(turtle.access).isSuccess, "Crafting succeeded")

                // And check item was crafted
                helper.assertContainerExactly(
                    turtlePos,
                    listOf(
                        ItemStack(Items.STONE_PICKAXE), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ),
                )
            }
        }
    }

    @GameTest(template = Structures.DEFAULT)
    fun Equip_tool_in_menu(helper: GameTestHelper) = helper.immediate {
        val pos = BlockPos(2, 1, 2)
        helper.setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
        val turtle = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
        val player = helper.makeMockPlayer(GameType.SURVIVAL)
        val menu = turtle.createMenu(1, player.inventory, player) as TurtleMenu
        val pickaxe = ItemStack(Items.DIAMOND_PICKAXE)
        val upgrade = TurtleUpgrades.instance().get(helper.level.registryAccess(), pickaxe)
        assertEquals(Identifier.withDefaultNamespace("diamond_pickaxe"), upgrade?.upgradeHolder?.key()?.identifier())

        val left = menu.slots.filterIsInstance<UpgradeSlot>().first()
        assertTrue(left.mayPlace(pickaxe))
        assertFalse(left.mayPlace(ItemStack(Items.DIRT)))
        player.inventory.setItem(9, pickaxe)
        menu.clicked(16, 0, ContainerInput.PICKUP, player)
        assertTrue(menu.carried.`is`(Items.DIAMOND_PICKAXE))
        menu.clicked(left.index, 0, ContainerInput.PICKUP, player)
        assertTrue(menu.carried.isEmpty)
        assertEquals(upgrade?.upgrade, turtle.access.getUpgrade(TurtleSide.LEFT)?.upgrade)
        menu.clicked(left.index, 0, ContainerInput.PICKUP, player)
        menu.clicked(0, 0, ContainerInput.PICKUP, player)
        assertTrue(menu.carried.isEmpty)
        assertNull(turtle.access.getUpgrade(TurtleSide.LEFT))
        assertTrue(turtle.getItem(0).`is`(Items.DIAMOND_PICKAXE))
    }

    @GameTest(template = "turtle_test.equip_tool", tag = TestTags.CLIENT)
    fun Equip_tool_with_mouse(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 1, 2)
        thenExecute {
            helper.positionAt(BlockPos(2, 1, 1))
            val player = helper.level.randomPlayer!!
            player.inventory.clearContent()
            helper.useBlock(pos, player)
        }
        thenIdle(2)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            val left = menu.slots.filterIsInstance<UpgradeSlot>().first()
            assertTrue(left.mayPlace(menu.getSlot(0).item), "Client recognizes the diamond pickaxe")
            clickTurtleSlot(0)
            assertTrue(menu.carried.`is`(Items.DIAMOND_PICKAXE))
            clickTurtleSlot(left.index)
            assertTrue(menu.carried.isEmpty, "Releasing on the left upgrade slot should place the pickaxe")
            assertTrue(left.item.`is`(Items.DIAMOND_PICKAXE))
        }
        thenWaitUntil {
            val turtle = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            helper.assertTrue(turtle.access.getUpgrade(TurtleSide.LEFT) != null, "Server did not equip the pickaxe")
        }
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            clickTurtleSlot(menu.slots.filterIsInstance<UpgradeSlot>().first().index)
            clickTurtleSlot(16)
            assertTrue(menu.carried.isEmpty && menu.getSlot(16).item.`is`(Items.DIAMOND_PICKAXE), "Place in player inventory")
            clickTurtleSlot(16)
            clickTurtleSlot(0)
            assertTrue(menu.carried.isEmpty && menu.getSlot(0).item.`is`(Items.DIAMOND_PICKAXE), "Place in turtle inventory")
        }
        thenWaitUntil {
            val turtle = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            val menu = helper.level.randomPlayer!!.containerMenu as TurtleMenu
            helper.assertTrue(turtle.access.getUpgrade(TurtleSide.LEFT) == null, "Server did not remove the upgrade")
            helper.assertTrue(menu.carried.isEmpty && menu.getSlot(16).item.isEmpty, "Server cursor or player slot still occupied")
            helper.assertTrue(turtle.getItem(0).`is`(Items.DIAMOND_PICKAXE), "Server did not receive the pickaxe back")
        }
    }

    /**
     * `turtle.equipLeft` equips a tool.
     */
    @GameTest
    fun Equip_tool(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.equipLeft().await().assertArrayEquals(true)
        }
        thenExecute {
            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java)
            assertEquals(
                helper.level.registryAccess().lookupOrThrow(ITurtleUpgrade.REGISTRY)
                    .getValue(Identifier.withDefaultNamespace("diamond_pickaxe")),
                turtle.access.getUpgrade(TurtleSide.LEFT)?.upgrade,
            )
        }
    }

    /**
     * `turtle.equipLeft` equips a stack with multiple items
     *
     * @see [#2533](https://github.com/cc-tweaked/CC-Tweaked/issues/2533)
     */
    @GameTest
    fun Equip_upgrade_stack(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.equipLeft().await().assertArrayEquals(true)
        }
        thenExecute {
            val turtlePos = BlockPos(2, 1, 2)
            val turtle = helper.getBlockEntity(turtlePos, TurtleBlockEntity::class.java)
            val access = turtle.access as TurtleAccessInternal

            assertEquals(
                helper.level.registryAccess().getOrThrow(SPEAKER),
                access.getUpgradeWithData(TurtleSide.LEFT)?.upgradeHolder,
            )
            helper.assertContainerExactly(
                turtlePos,
                listOf(
                    ItemStack(ModRegistry.Items.SPEAKER.get(), 63),
                    ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()),
                ),
            )
        }
    }

    /**
     * Test opening a modem updates the upgrade's data.
     */
    @GameTest
    fun Modem_upgrade_data(helper: GameTestHelper) = helper.sequence {
        val modem = helper.level.registryAccess().getOrThrow(MODEM)
        val modemItem = ItemStackTemplate(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get())

        thenExecuteAfter(1) {
            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java)
            val access = turtle.access as TurtleAccessInternal

            // Check the modem starts off.
            assertEquals(
                UpgradeData.of(
                    modem,
                    modemItem,
                    DataComponentPatch.builder().set(ModRegistry.DataComponents.ON.get(), false).build(),
                ),
                access.getUpgradeWithData(TurtleSide.LEFT),
            )
        }

        thenOnComputer {
            getApi<PeripheralAPI>().call(context, ObjectArguments("left", "open", 1))
        }

        thenExecuteAfter(1) {
            val turtle = helper.getBlockEntity(BlockPos(2, 1, 2), TurtleBlockEntity::class.java)
            val access = turtle.access as TurtleAccessInternal

            // Check the upgrade's data now contains "on".
            assertEquals(
                UpgradeData.of(
                    modem,
                    modemItem,
                    DataComponentPatch.builder().set(ModRegistry.DataComponents.ON.get(), true).build(),
                ),
                access.getUpgradeWithData(TurtleSide.LEFT),
            )

            // If we were to break the turtle, no data is preserved for modems.
            val item = turtle.blockState.getCloneItemStack(turtle.level!!, turtle.blockPos, false)
            val itemUpgrade = TurtleItem.getUpgradeWithData(item, TurtleSide.LEFT)
            assertEquals(
                UpgradeData.of(modem, modemItem, DataComponentPatch.EMPTY),
                itemUpgrade,
            )
        }
    }

    /**
     * Assert we can push and pull items from a shulker box.
     */
    fun Shulker_push_pull(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            callPeripheral("left", "pullItems").assertArrayEquals(32)
            callPeripheral("left", "list")
                .assertArrayEquals(mapOf(1 to mapOf("name" to "minecraft:dirt", "count" to 32)))
            callPeripheral("left", "pushItems", 1).assertArrayEquals(32)
            callPeripheral("left", "list").assertArrayEquals(emptyMap<Any, Any>())
        }
    }

    /**
     * Tests a robot can break a block that explodes without being destroyed.
     *
     * @see [#585](https://github.com/cc-tweaked/CC-Tweaked/issues/585).
     */
    @GameTest
    fun Breaks_exploding_block(context: GameTestHelper) = context.sequence {
        thenOnComputer { turtle.dig(Optional.empty()) }
        thenWaitUntil {
            context.assertBlockPresent(Blocks.AIR, BlockPos(2, 1, 3))
            context.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 1, 2))
        }
        thenExecute {
            context.assertItemEntityCountIs(ModRegistry.Items.TURTLE_NORMAL.get(), 0)
            context.assertContainerExactly(
                BlockPos(2, 1, 2),
                listOf(ItemStack(Items.BONE_BLOCK, 64), ItemStack(Items.BONE_BLOCK)),
            )
        }
    }

    /**
     * Asserts items can be inserted into a turtle.
     */
    @GameTest
    fun Can_insert_items(helper: GameTestHelper) = helper.sequence {
        thenWaitUntil {
            helper.assertContainerExactly(BlockPos(2, 1, 2), listOf(ItemStack(ModRegistry.Items.COMPUTER_NORMAL.get())))
        }
    }

    /**
     * Asserts items can be removed from a turtle.
     */
    @GameTest
    fun Can_extract_items(helper: GameTestHelper) = helper.sequence {
        thenWaitUntil { helper.assertContainerLikeEmpty(BlockPos(2, 2, 2)) }
    }

    /**
     * Test that turtles can be crafted with upgrades.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Can_upgrades_be_crafted(helper: GameTestHelper) = helper.immediate {
        fun turtle(left: UpgradeData<ITurtleUpgrade>? = null, right: UpgradeData<ITurtleUpgrade>? = null): ItemStack {
            val stack = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
            if (left != null) stack.set(ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get(), left)
            if (right != null) stack.set(ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get(), right)
            return stack
        }

        val pick = TurtleUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.DIAMOND_PICKAXE))!!
        val sword = TurtleUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.DIAMOND_SWORD))!!

        // Check we can craft with upgrades
        assertThat(
            "Craft with item on left equips on right",
            helper.craftItem(
                ItemStack(Items.DIAMOND_PICKAXE), turtle(), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(right = pick)),
        )
        assertThat(
            "Craft with item on right equips on left",
            helper.craftItem(
                ItemStack.EMPTY, turtle(), ItemStack(Items.DIAMOND_PICKAXE),
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(left = pick)),
        )
        assertThat(
            "Craft with two items",
            helper.craftItem(
                ItemStack(Items.DIAMOND_SWORD), turtle(), ItemStack(Items.DIAMOND_PICKAXE),
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(left = pick, right = sword)),
        )
        assertThat(
            "Maintains upgrades",
            helper.craftItem(
                ItemStack(Items.DIAMOND_SWORD), turtle(left = pick), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(left = pick, right = sword)),
        )

        // Cannot craft when already have item
        helper.assertNotCraftable(
            ItemStack.EMPTY, turtle(left = sword), ItemStack(Items.DIAMOND_PICKAXE),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )

        // Cannot craft with an invalid upgrade
        helper.assertNotCraftable(
            ItemStack.EMPTY, turtle(), ItemStack(Items.DIRT),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )

        // Cannot craft with extra items in the inventory
        helper.assertNotCraftable(
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.DIRT),
            ItemStack.EMPTY, turtle(), ItemStack(Items.DIAMOND_PICKAXE),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )
        helper.assertNotCraftable(
            ItemStack.EMPTY, turtle(), ItemStack(Items.DIAMOND_PICKAXE),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.DIRT),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )
    }

    /**
     * Render turtles as an item.
     */
    @GameTest(tag = TestTags.CLIENT)
    fun Render_turtle_items(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.positionAtArmorStand() }
        thenScreenshot()
    }

    /**
     * Render turtles as a block entity.
     */
    @GameTest(tag = TestTags.CLIENT)
    fun Render_turtle_blocks(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.positionAtArmorStand() }
        thenScreenshot()
    }

    companion object {
        private fun id(key: Identifier): ResourceKey<ITurtleUpgrade> =
            ResourceKey.create(ITurtleUpgrade.REGISTRY, key)

        private val WOODEN_PICKAXE = id(Identifier.fromNamespaceAndPath("cctest", "wooden_pickaxe"))
        private val SPEAKER = id(Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "speaker"))
        private val MODEM = id(Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "wireless_modem_normal"))
    }
}

private fun ClientTestHelper.clickTurtleSlot(index: Int) {
    val screen = minecraft.gui.screen()!!
    val widget = screen.children().filterIsInstance<SlotGroup>().flatMap { it.children() }.single { it.slot().index == index }
    val x = widget.x + widget.width / 2.0
    val y = widget.y + widget.height / 2.0
    // The container screen uses MouseHandler's live position to find the hovered slot.
    val window = minecraft.window
    minecraft.mouseHandler.onMove(window.handle(), x * window.screenWidth / window.guiScaledWidth, y * window.screenHeight / window.guiScaledHeight, 0.0, 0.0)
    val event = MouseButtonEvent(x, y, MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0))
    screen.mouseClicked(event, false)
    screen.mouseReleased(event)
}

private val LuaTaskContext.turtle get() = getApi<TurtleAPI>()

private suspend fun LuaTaskContext.getTurtleItemDetail(slot: Int = 1, detailed: Boolean = false): Map<String, *> {
    val item = turtle.getItemDetail(context, Optional.of(slot), Optional.of(detailed)).await()
    assertThat("Returns details", item, array(instanceOf(Map::class.java)))

    @Suppress("UNCHECKED_CAST")
    return item!![0] as Map<String, *>
}
