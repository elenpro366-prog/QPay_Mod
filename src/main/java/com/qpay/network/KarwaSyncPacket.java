package com.qpay.network;

import com.qpay.client.ClientKarwaData;
import com.qpay.client.ClientKarwaData.KarwaOrderView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class KarwaSyncPacket {

    private final List<KarwaOrderView> orders;

    public KarwaSyncPacket(List<KarwaOrderView> orders) {
        this.orders = orders == null
                ? new ArrayList<>()
                : new ArrayList<>(orders);
    }

    public static void encode(
            KarwaSyncPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeVarInt(packet.orders.size());

        for (KarwaOrderView order : packet.orders) {
            buffer.writeLong(order.id);

            buffer.writeUtf(order.passengerName, 64);
            buffer.writeUtf(order.driverName, 64);
            buffer.writeUtf(order.driverPlate, 32);

            buffer.writeDouble(order.pickupX);
            buffer.writeDouble(order.pickupY);
            buffer.writeDouble(order.pickupZ);

            buffer.writeDouble(order.destinationX);
            buffer.writeDouble(order.destinationY);
            buffer.writeDouble(order.destinationZ);

            buffer.writeDouble(order.distance);
            buffer.writeLong(order.fare);

            buffer.writeUtf(order.status, 32);

            buffer.writeBoolean(order.hasDriverPosition);
            buffer.writeDouble(order.driverX);
            buffer.writeDouble(order.driverY);
            buffer.writeDouble(order.driverZ);
        }
    }

    public static KarwaSyncPacket decode(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();

        if (count < 0 || count > 500) {
            throw new IllegalArgumentException(
                    "Invalid Karwa order count: " + count
            );
        }

        List<KarwaOrderView> orders = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            long id = buffer.readLong();

            String passengerName = buffer.readUtf(64);
            String driverName = buffer.readUtf(64);
            String driverPlate = buffer.readUtf(32);

            double pickupX = buffer.readDouble();
            double pickupY = buffer.readDouble();
            double pickupZ = buffer.readDouble();

            double destinationX = buffer.readDouble();
            double destinationY = buffer.readDouble();
            double destinationZ = buffer.readDouble();

            double distance = buffer.readDouble();
            long fare = buffer.readLong();

            String status = buffer.readUtf(32);

            boolean hasDriverPosition = buffer.readBoolean();

            double driverX = buffer.readDouble();
            double driverY = buffer.readDouble();
            double driverZ = buffer.readDouble();

            orders.add(new KarwaOrderView(
                    id,
                    passengerName,
                    driverName,
                    driverPlate,
                    pickupX,
                    pickupY,
                    pickupZ,
                    destinationX,
                    destinationY,
                    destinationZ,
                    distance,
                    fare,
                    status,
                    driverX,
                    driverY,
                    driverZ,
                    hasDriverPosition
            ));
        }

        return new KarwaSyncPacket(orders);
    }

    public static void handle(
            KarwaSyncPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT,
                        () -> () -> ClientKarwaData.setOrders(packet.orders)
                )
        );

        context.setPacketHandled(true);
    }
}