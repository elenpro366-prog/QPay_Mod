
package com.qpay.items;

import com.qpay.QPayMod;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(
                    ForgeRegistries.ITEMS,
                    QPayMod.MOD_ID
            );

    public static final RegistryObject<Item> SMARTPHONE =
            ITEMS.register("smartphone", () ->
                    new SmartphoneItem(
                            new Item.Properties()
                                    .stacksTo(1)
                                    .tab(CreativeModeTab.TAB_TOOLS),
                            false
                    )
            );

    public static final RegistryObject<Item> CREATIVE_SMARTPHONE =
            ITEMS.register("creative_smartphone", () ->
                    new SmartphoneItem(
                            new Item.Properties()
                                    .stacksTo(1)
                                    .tab(CreativeModeTab.TAB_TOOLS),
                            true
                    )
            );
}
