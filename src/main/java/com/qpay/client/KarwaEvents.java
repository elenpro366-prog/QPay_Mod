
package com.qpay.karwa;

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
public final class KarwaEvents {

    private KarwaEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }

        if (player.level.dimension() != Level.OVERWORLD) {
            return;
        }

        // Обновляем координаты не каждый тик, а раз в полсекунды.
        if (player.tickCount % 10 != 0) {
            return;
        }

        KarwaSavedData data = KarwaSavedData.get(player);

        if (data.updateDriverPosition(player)) {
            QPayNetwork.syncKarwa(player);
        }
    }
}
