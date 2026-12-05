
package com.qpay.network;

import com.qpay.karwa.KarwaSavedData;
import com.qpay.karwa.KarwaSavedData.OrderStatus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class KarwaActionPacket {

    public static final String CREATE_ORDER = "create_order";
    public static final String CREATE_ORDER_AT = "create_order_at";
    public static final String ACCEPT_ORDER = "accept_order";
    public static final String DECLINE_ORDER = "decline_order";
    public static final String CANCEL_ORDER = "cancel_order";
    public static final String UPDATE_STATUS = "update_status";
    public static final String SET_PLATE = "set_plate";
    public static final String REQUEST_SYNC = "request_sync";

    private final String action;
    private final long orderId;

    private final double pickupX;
    private final double pickupY;
    private final double pickupZ;

    private final double destinationX;
    private final double destinationY;
    private final double destinationZ;

    private final String value;

    public KarwaActionPacket(
            String action,
            long orderId,
            double pickupX,
            double pickupY,
            double pickupZ,
            double destinationX,
            double destinationY,
            double destinationZ,
            String value
    ) {
        this.action = action == null ? "" : action;
        this.orderId = orderId;

        this.pickupX = pickupX;
        this.pickupY = pickupY;
        this.pickupZ = pickupZ;

        this.destinationX = destinationX;
        this.destinationY = destinationY;
        this.destinationZ = destinationZ;

        this.value = value == null ? "" : value;
    }

    public static void encode(
            KarwaActionPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeUtf(packet.action, 32);
        buffer.writeLong(packet.orderId);

        buffer.writeDouble(packet.pickupX);
        buffer.writeDouble(packet.pickupY);
        buffer.writeDouble(packet.pickupZ);

        buffer.writeDouble(packet.destinationX);
        buffer.writeDouble(packet.destinationY);
        buffer.writeDouble(packet.destinationZ);

        buffer.writeUtf(packet.value, 64);
    }

    public static KarwaActionPacket decode(FriendlyByteBuf buffer) {
        return new KarwaActionPacket(
                buffer.readUtf(32),
                buffer.readLong(),

                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readDouble(),

                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readDouble(),

                buffer.readUtf(64)
        );
    }

    public static void handle(
            KarwaActionPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();

            if (player == null) {
                return;
            }

            KarwaSavedData data = KarwaSavedData.get(player);

            switch (packet.action) {
                case REQUEST_SYNC:
                    QPayNetwork.syncKarwa(player);
                    return;

                case CREATE_ORDER:
                    data.createOrder(
                            player,
                            packet.destinationX,
                            packet.destinationY,
                            packet.destinationZ
                    );
                    break;

                case CREATE_ORDER_AT:
                    data.createOrderAt(
                            player,
                            packet.pickupX,
                            packet.pickupZ,
                            packet.destinationX,
                            packet.destinationZ
                    );
                    break;

                case ACCEPT_ORDER:
                    data.acceptOrder(player, packet.orderId);
                    break;

                case DECLINE_ORDER:
                    data.declineOrder(player, packet.orderId);
                    break;

                case CANCEL_ORDER:
                    data.updateOrderStatus(
                            player,
                            packet.orderId,
                            OrderStatus.CANCELLED
                    );
                    break;

                case UPDATE_STATUS:
                    try {
                        OrderStatus status =
                                OrderStatus.valueOf(packet.value);

                        data.updateOrderStatus(
                                player,
                                packet.orderId,
                                status
                        );
                    } catch (IllegalArgumentException ignored) {
                        // Неизвестный статус от клиента игнорируется.
                    }
                    break;

                case SET_PLATE:
                    data.setDriverPlate(player, packet.value);
                    break;

                default:
                    return;
            }

            QPayNetwork.syncKarwa(player);
        });

        context.setPacketHandled(true);
    }

    public static KarwaActionPacket requestSync() {
        return simple(REQUEST_SYNC, 0L, "");
    }

    /**
     * Старый способ создания заказа:
     * точка посадки определяется положением пассажира.
     */
    public static KarwaActionPacket createOrder(
            double destinationX,
            double destinationY,
            double destinationZ
    ) {
        return new KarwaActionPacket(
                CREATE_ORDER,
                0L,
                0.0D,
                0.0D,
                0.0D,
                destinationX,
                destinationY,
                destinationZ,
                ""
        );
    }

    /**
     * Новый способ:
     * обе точки выбираются пассажиром на карте.
     */
    public static KarwaActionPacket createOrderAt(
            double pickupX,
            double pickupZ,
            double destinationX,
            double destinationZ
    ) {
        return new KarwaActionPacket(
                CREATE_ORDER_AT,
                0L,
                pickupX,
                0.0D,
                pickupZ,
                destinationX,
                0.0D,
                destinationZ,
                ""
        );
    }

    public static KarwaActionPacket acceptOrder(long orderId) {
        return simple(ACCEPT_ORDER, orderId, "");
    }

    public static KarwaActionPacket declineOrder(long orderId) {
        return simple(DECLINE_ORDER, orderId, "");
    }

    public static KarwaActionPacket cancelOrder(long orderId) {
        return simple(CANCEL_ORDER, orderId, "");
    }

    public static KarwaActionPacket updateStatus(
            long orderId,
            OrderStatus status
    ) {
        return simple(UPDATE_STATUS, orderId, status.name());
    }

    public static KarwaActionPacket setPlate(String plate) {
        return simple(SET_PLATE, 0L, plate);
    }

    private static KarwaActionPacket simple(
            String action,
            long orderId,
            String value
    ) {
        return new KarwaActionPacket(
                action,
                orderId,
                0.0D, 0.0D, 0.0D,
                0.0D, 0.0D, 0.0D,
                value
        );
    }
}
