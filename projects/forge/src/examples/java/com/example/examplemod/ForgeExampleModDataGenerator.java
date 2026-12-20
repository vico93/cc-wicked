package com.example.examplemod;

import com.example.examplemod.data.TurtleUpgradeProvider;
import dan200.computercraft.api.client.turtle.TurtleUpgradeModel;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.RegistryDataLoader;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.data.JsonCodecProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;

import java.util.concurrent.CompletableFuture;

/**
 * Data generators for the Forge version of our example mod.
 */
@EventBusSubscriber
public class ForgeExampleModDataGenerator {
    @SubscribeEvent
    public static void gather(GatherDataEvent.Client event) {
        var pack = event.getGenerator().getVanillaPack(true);
        var world = event.registries().thenApply(registries -> HolderLookup.Provider.create(registries.listRegistries()
            .filter(lookup -> RegistryDataLoader.RELOADABLE_REGISTRIES.stream().noneMatch(data -> data.key() == lookup.key()))));
        addTurtleUpgrades(pack, world);
    }

    // @start region=turtle_upgrades
    private static void addTurtleUpgrades(DataGenerator.PackGenerator pack, CompletableFuture<HolderLookup.Provider> registries) {
        TurtleUpgradeProvider.addTurtleUpgrades(pack, registries);
        pack.addProvider(o -> new JsonCodecProvider<>(o, PackOutput.Target.RESOURCE_PACK, TurtleUpgradeModel.SOURCE, TurtleUpgradeModel.CODEC, registries) {
            @Override
            protected void gather() {
                TurtleUpgradeProvider.addUpgradeModels(this::unconditional);
            }
        });
    }
    // @end region=turtle_upgrades
}
