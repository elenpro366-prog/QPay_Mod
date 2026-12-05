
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

        if (!Level.OVERWORLD.equals(player.level.dimension())) {
            return;
        }

        KarwaSavedData data = KarwaSavedData.get(player);

        // Обновляем координаты водителя каждые 10 тиков.
        if (player.tickCount % 10 == 0) {
            if (data.updateDriverPosition(player)) {
                QPayNetwork.syncKarwa(player);
            }
        }

        // Периодически синхронизируем заказы,
        // даже если игрок не перемещается.
        if (player.tickCount % 40 == 0) {
            QPayNetwork.syncKarwa(player);
        }
    }
}
