
package com.qpay.network;

import com.qpay.maps.QMapsSavedData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

public class QMapsSyncRequestPacket {

    public static void encode(
            QMapsSyncRequestPacket packet,
            FriendlyByteBuf buffer
    ) {
    }

    public static QMapsSyncRequestPacket decode(
            FriendlyByteBuf buffer
    ) {
        return new QMapsSyncRequestPacket();
    }

    public static void handle(
            QMapsSyncRequestPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();

            if (player == null
                    || player.getLevel().dimension() != Level.OVERWORLD) {
                return;
            }

            QMapsSavedData data = QMapsSavedData.get(player.getLevel());

            QPayNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new QMapsDataSyncPacket(
                            data.getRoads(),
                            data.getIntersections(),
                            data.getMapObjects()
                    )
            );
        });

        context.setPacketHandled(true);
    }
}
