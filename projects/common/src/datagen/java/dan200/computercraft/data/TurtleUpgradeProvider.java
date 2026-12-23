// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.data;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.ComputerCraftTags;
import dan200.computercraft.api.client.turtle.BasicUpgradeModel;
import dan200.computercraft.api.client.turtle.ItemUpgradeModel;
import dan200.computercraft.api.client.turtle.SelectUpgradeModel;
import dan200.computercraft.api.client.turtle.TurtleUpgradeModel;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.turtle.TurtleToolBuilder;
import dan200.computercraft.api.turtle.TurtleToolDurability;
import dan200.computercraft.api.turtle.TurtleVerb;
import dan200.computercraft.client.turtle.TurtleShulkerModel;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.turtle.upgrades.TurtleCraftingTable;
import dan200.computercraft.shared.turtle.upgrades.TurtleModem;
import dan200.computercraft.shared.turtle.upgrades.TurtleSpeaker;
import dan200.computercraft.shared.turtle.upgrades.TurtleStorage;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.function.BiConsumer;

import static dan200.computercraft.api.turtle.TurtleToolBuilder.tool;

class TurtleUpgradeProvider {
    private static final ResourceKey<ITurtleUpgrade> SPEAKER = id("speaker");
    private static final ResourceKey<ITurtleUpgrade> CRAFTING_TABLE = vanilla("crafting_table");
    private static final ResourceKey<ITurtleUpgrade> BOW = vanilla("bow");
    private static final ResourceKey<ITurtleUpgrade> CROSSBOW = vanilla("crossbow");
    private static final ResourceKey<ITurtleUpgrade> MACE = vanilla("mace");
    private static final ResourceKey<ITurtleUpgrade> TRIDENT = vanilla("trident");
    private static final ResourceKey<ITurtleUpgrade> SHEARS = vanilla("shears");
    private static final ResourceKey<ITurtleUpgrade> WIRELESS_MODEM_NORMAL = id("wireless_modem_normal");
    private static final ResourceKey<ITurtleUpgrade> WIRELESS_MODEM_ADVANCED = id("wireless_modem_advanced");

    // CC: Wicked: every vanilla tool material above stone can be equipped by a turtle.
    // The tiers reflect material quality: netherite takes the old diamond behaviour
    // (enchantable, never consumes durability), diamond/iron/gold are enchantable but
    // consume durability when enchanted, and copper rejects enchanted tools entirely.
    // Axes and swords scale from the original diamond values (axe 6.0, sword 9.0).
    // Spears use vanilla jab damage: 1 plus the material's attack damage bonus.
    private record ToolSet(
        String material, boolean allowEnchantments, TurtleToolDurability consumeDurability,
        float axeDamage, float swordDamage, float spearDamage
    ) {
    }

    private static final ToolSet[] TOOL_SETS = {
        new ToolSet("copper", false, TurtleToolDurability.ALWAYS, 6.0f, 6.4f, 2.0f),
        new ToolSet("iron", true, TurtleToolDurability.WHEN_ENCHANTED, 6.0f, 7.7f, 3.0f),
        new ToolSet("golden", true, TurtleToolDurability.WHEN_ENCHANTED, 4.7f, 5.1f, 1.0f),
        new ToolSet("diamond", true, TurtleToolDurability.WHEN_ENCHANTED, 6.0f, 9.0f, 4.0f),
        new ToolSet("netherite", true, TurtleToolDurability.NEVER, 6.7f, 10.3f, 5.0f),
    };

    private static final String[] TOOL_TYPES = {"axe", "pickaxe", "hoe", "shovel", "sword", "spear"};

    private static final ResourceKey<ITurtleUpgrade> SHULKER = id("shulker");
    private static final ResourceKey<ITurtleUpgrade> BUNDLE = id("bundle");

    private static ResourceKey<ITurtleUpgrade> id(String id) {
        return ResourceKey.create(ITurtleUpgrade.REGISTRY, Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, id));
    }

    private static ResourceKey<ITurtleUpgrade> vanilla(String id) {
        // Naughty, please don't do this. Mostly here for some semblance of backwards compatibility.
        return ResourceKey.create(ITurtleUpgrade.REGISTRY, Identifier.fromNamespaceAndPath("minecraft", id));
    }

    private static TurtleToolBuilder enchantableTool(ResourceKey<ITurtleUpgrade> id, Item item) {
        return tool(id, item).allowEnchantments().consumeDurability(TurtleToolDurability.WHEN_ENCHANTED);
    }

    public static void register(BootstrapContext<ITurtleUpgrade> upgrades) {
        upgrades.register(SPEAKER, new TurtleSpeaker(Ingredient.of(ModRegistry.Items.SPEAKER.get())));
        upgrades.register(CRAFTING_TABLE, new TurtleCraftingTable(Ingredient.of(Items.CRAFTING_TABLE)));
        upgrades.register(WIRELESS_MODEM_NORMAL, new TurtleModem(Ingredient.of(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(WIRELESS_MODEM_ADVANCED, new TurtleModem(Ingredient.of(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get()), true));

        enchantableTool(BOW, Items.BOW).verbs(TurtleVerb.USE).register(upgrades);
        enchantableTool(CROSSBOW, Items.CROSSBOW).verbs(TurtleVerb.USE).register(upgrades);
        enchantableTool(MACE, Items.MACE).verbs(TurtleVerb.ATTACK).damageMultiplier(6.0f).register(upgrades);
        enchantableTool(TRIDENT, Items.TRIDENT).verbs(TurtleVerb.ATTACK, TurtleVerb.USE).damageMultiplier(9.0f).register(upgrades);
        enchantableTool(SHEARS, Items.SHEARS)
            .verbs(TurtleVerb.USE, TurtleVerb.DIG)
            .breakable(ComputerCraftTags.Blocks.TURTLE_SHEARS_BREAKABLE)
            .register(upgrades);

        for (var set : TOOL_SETS) {
            for (var type : TOOL_TYPES) {
                var name = set.material() + "_" + type;
                var item = upgrades.lookup(Registries.ITEM)
                    .getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.withDefaultNamespace(name)))
                    .value();
                TurtleToolBuilder builder = tool(vanilla(name), item)
                    .adjective(Component.translatable("upgrade.minecraft.diamond_" + type + ".adjective"))
                    .consumeDurability(set.consumeDurability());
                if (set.allowEnchantments()) builder.allowEnchantments();
                switch (type) {
                    case "axe" -> builder.damageMultiplier(set.axeDamage());
                    case "hoe" -> builder.breakable(ComputerCraftTags.Blocks.TURTLE_HOE_BREAKABLE);
                    case "shovel" -> builder.breakable(ComputerCraftTags.Blocks.TURTLE_SHOVEL_BREAKABLE);
                    case "spear" -> builder.verbs(TurtleVerb.ATTACK).damageMultiplier(set.spearDamage());
                    case "sword" -> {
                        builder.breakable(ComputerCraftTags.Blocks.TURTLE_SWORD_BREAKABLE);
                        builder.damageMultiplier(set.swordDamage());
                    }
                    default -> {
                    }
                }
                builder.register(upgrades);
            }
        }
    }

    public static void registerStorage(BootstrapContext<ITurtleUpgrade> upgrades) {
        upgrades.register(SHULKER, new TurtleStorage(Ingredient.of(upgrades.lookup(Registries.ITEM).getOrThrow(PlatformHelper.get().getRecipeIngredients().shulkerBox()))));
        upgrades.register(BUNDLE, new TurtleStorage(Ingredient.of(upgrades.lookup(Registries.ITEM).getOrThrow(ItemTags.BUNDLES))));
    }

    public static void addModels(BiConsumer<Identifier, TurtleUpgradeModel.Unbaked> out) {
        out.accept(SPEAKER.identifier(), BasicUpgradeModel.unbaked(
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "block/turtle_speaker_left"),
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "block/turtle_speaker_right")
        ));
        out.accept(CRAFTING_TABLE.identifier(), BasicUpgradeModel.unbaked(
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "block/turtle_crafting_table_left"),
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "block/turtle_crafting_table_right")
        ));

        out.accept(WIRELESS_MODEM_NORMAL.identifier(), createModemModel("normal"));
        out.accept(WIRELESS_MODEM_ADVANCED.identifier(), createModemModel("advanced"));
        out.accept(BOW.identifier(), ItemUpgradeModel.unbaked());
        out.accept(CROSSBOW.identifier(), ItemUpgradeModel.unbaked());
        out.accept(MACE.identifier(), ItemUpgradeModel.unbaked());
        out.accept(TRIDENT.identifier(), ItemUpgradeModel.unbaked());
        out.accept(SHEARS.identifier(), ItemUpgradeModel.unbaked());

        for (var set : TOOL_SETS) {
            for (var type : TOOL_TYPES) {
                out.accept(vanilla(set.material() + "_" + type).identifier(), ItemUpgradeModel.unbaked());
            }
        }

        out.accept(SHULKER.identifier(), TurtleShulkerModel.unbaked());
        out.accept(BUNDLE.identifier(), ItemUpgradeModel.unbaked());
    }

    private static TurtleUpgradeModel.Unbaked createModemModel(String type) {
        return SelectUpgradeModel.onComponent(ModRegistry.DataComponents.ON.get())
            .when(false, createBaseModemModel(type, "off"))
            .when(true, createBaseModemModel(type, "on"))
            .fallback(createBaseModemModel(type, "off"))
            .create();
    }

    private static TurtleUpgradeModel.Unbaked createBaseModemModel(String type, String state) {
        return BasicUpgradeModel.unbaked(
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "block/turtle_modem_" + type + "_" + state + "_left"),
            Identifier.fromNamespaceAndPath(ComputerCraftAPI.MOD_ID, "block/turtle_modem_" + type + "_" + state + "_right")
        );
    }
}
