// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.impl.upgrades;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dan200.computercraft.api.turtle.TurtleToolDurability;
import dan200.computercraft.api.turtle.TurtleVerb;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Optional;

/**
 * The template for a turtle tool.
 *
 * @param adjective         The adjective for this tool.
 * @param item              The tool used.
 * @param damageMultiplier  The damage multiplier for this tool.
 * @param allowEnchantments Whether to allow enchantments.
 * @param consumeDurability When to consume durability.
 * @param breakable         The items breakable by this tool.
 * @param verbs             The actions this tool supports.
 */
public record TurtleToolSpec(
    Component adjective,
    Ingredient item,
    float damageMultiplier,
    boolean allowEnchantments,
    TurtleToolDurability consumeDurability,
    Optional<TagKey<Block>> breakable,
    List<TurtleVerb> verbs
) {
    public static final float DEFAULT_DAMAGE_MULTIPLIER = 3.0f;
    public static final List<TurtleVerb> DEFAULT_VERBS = List.of(TurtleVerb.values());

    public TurtleToolSpec {
        verbs = List.copyOf(verbs);
    }

    public static final MapCodec<TurtleToolSpec> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        ComponentSerialization.CODEC.fieldOf("adjective").forGetter(TurtleToolSpec::adjective),
        Ingredient.CODEC.fieldOf("item").forGetter(TurtleToolSpec::item),
        Codec.FLOAT.optionalFieldOf("damageMultiplier", DEFAULT_DAMAGE_MULTIPLIER).forGetter(TurtleToolSpec::damageMultiplier),
        Codec.BOOL.optionalFieldOf("allowEnchantments", false).forGetter(TurtleToolSpec::allowEnchantments),
        TurtleToolDurability.CODEC.optionalFieldOf("consumeDurability", TurtleToolDurability.NEVER).forGetter(TurtleToolSpec::consumeDurability),
        TagKey.codec(Registries.BLOCK).optionalFieldOf("breakable").forGetter(TurtleToolSpec::breakable),
        TurtleVerb.CODEC.listOf().optionalFieldOf("verbs", DEFAULT_VERBS).forGetter(TurtleToolSpec::verbs)
    ).apply(instance, TurtleToolSpec::new));
}
