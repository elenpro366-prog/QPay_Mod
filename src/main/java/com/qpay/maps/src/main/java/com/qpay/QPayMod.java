
package com.qpay;

import com.qpay.items.ModItems;
import com.qpay.network.QPayNetwork;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(QPayMod.MOD_ID)
public class QPayMod {

    public static final String MOD_ID = "qpay";

    public QPayMod() {
        var modEventBus =
                FMLJavaModLoadingContext.get().getModEventBus();

        ModItems.ITEMS.register(modEventBus);

        QPayNetwork.register();

        System.out.println("[QPay] Mod successfully initialized!");
    }
}
