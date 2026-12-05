package com.qpay.client;

import com.qpay.karwa.KarwaSavedData;
import com.qpay.network.QPayNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = "qpay",
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public class KarwaEvents {

    private KarwaEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        if (!(event.player instanceof ServerPlayer)) {
            return;
        }

        ServerPlayer player = (ServerPlayer) event.player;

        if (player.getLevel().dimension() != Level.OVERWORLD) {
            return;
        }

        if (player.tickCount % 10 != 0) {
            return;
        }

        KarwaSavedData data = KarwaSavedData.get(player);

        if (data.updateDriverPosition(player)) {
            QPayNetwork.syncKarwa(player);
        }
    }
}