package com.qpay.karwa;

import com.qpay.QPayMod;
import com.qpay.network.QPayNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = QPayMod.MOD_ID,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public class KarwaTickHandler {

    private KarwaTickHandler() {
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

        if (!player.level.dimension().equals(Level.OVERWORLD)) {
            return;
        }

        KarwaSavedData data = KarwaSavedData.get(player);

        if (data.updateDriverPosition(player)) {
            QPayNetwork.syncKarwa(player);
        }
    }
}