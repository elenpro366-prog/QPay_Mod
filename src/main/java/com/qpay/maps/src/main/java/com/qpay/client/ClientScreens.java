
package com.qpay.client;

import net.minecraft.client.Minecraft;

public class ClientScreens {

    public static void open(boolean creative) {
        Minecraft.getInstance().setScreen(
                new SmartphoneScreen(creative)
        );
    }
}
