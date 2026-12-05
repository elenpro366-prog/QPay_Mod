
package com.qpay.network;

import com.qpay.QPayMod;
import com.qpay.bank.BankSavedData;
import com.qpay.client.ClientKarwaData.KarwaOrderView;
import com.qpay.karwa.KarwaSavedData;
import com.qpay.karwa.KarwaSavedData.KarwaOrder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class QPayNetwork {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(
                    new ResourceLocation(QPayMod.MOD_ID, "main"),
                    () -> PROTOCOL_VERSION,
                    PROTOCOL_VERSION::equals,
                    PROTOCOL_VERSION::equals
            );

    private static int packetId = 0;

    public static void register() {

        CHANNEL.registerMessage(
                packetId++,
                BankDataSyncPacket.class,
                BankDataSyncPacket::encode,
                BankDataSyncPacket::decode,
                BankDataSyncPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                BankAdminActionPacket.class,
                BankAdminActionPacket::encode,
                BankAdminActionPacket::decode,
                BankAdminActionPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                BankAdminResultPacket.class,
                BankAdminResultPacket::encode,
                BankAdminResultPacket::decode,
                BankAdminResultPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                KarwaActionPacket.class,
                KarwaActionPacket::encode,
                KarwaActionPacket::decode,
                KarwaActionPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                KarwaSyncPacket.class,
                KarwaSyncPacket::encode,
                KarwaSyncPacket::decode,
                KarwaSyncPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                QMapsActionPacket.class,
                QMapsActionPacket::encode,
                QMapsActionPacket::decode,
                QMapsActionPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                QMapsDataSyncPacket.class,
                QMapsDataSyncPacket::encode,
                QMapsDataSyncPacket::decode,
                QMapsDataSyncPacket::handle
        );

        CHANNEL.registerMessage(
                packetId++,
                QMapsSyncRequestPacket.class,
                QMapsSyncRequestPacket::encode,
                QMapsSyncRequestPacket::decode,
                QMapsSyncRequestPacket::handle
        );
    }

    public static void sendBankData(
            ServerPlayer player,
            String accountNumber,
            long balance,
            String cardType,
            List<String> transactions
    ) {
        CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new BankDataSyncPacket(
                        accountNumber,
                        balance,
                        cardType,
                        transactions
                )
        );
    }

    public static void sendAdminAction(
            String action,
            String target,
            long amount,
            String value
    ) {
        CHANNEL.sendToServer(
                new BankAdminActionPacket(
                        action,
                        target,
                        amount,
                        value
                )
        );
    }

    public static void sendAdminResult(
            ServerPlayer player,
            boolean success,
            String message,
            String playerInfo,
            long balance,
            String cardType
    ) {
        CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new BankAdminResultPacket(
                        success,
                        message,
                        playerInfo,
                        balance,
                        cardType
                )
        );
    }

    public static void sendQMapsAction(QMapsActionPacket packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void requestQMapsSync() {
        CHANNEL.sendToServer(new QMapsSyncRequestPacket());
    }

    public static void sendKarwaAction(KarwaActionPacket packet) {
        CHANNEL.sendToServer(packet);
    }

    public static List<String> formatTransactions(
            BankSavedData.BankAccount account
    ) {
        List<String> result = new ArrayList<>();

        List<BankSavedData.Transaction> source =
                account.getTransactions();

        int start = Math.max(0, source.size() - 3);

        for (int i = source.size() - 1; i >= start; i--) {
            BankSavedData.Transaction transaction = source.get(i);

            long amount = transaction.getAmount();

            String sign = amount >= 0 ? "+" : "-";

            String formattedAmount = amount == Long.MIN_VALUE
                    ? "9223372036854775808"
                    : String.valueOf(Math.abs(amount));

            result.add(
                    sign + formattedAmount + " ₽ "
                            + transaction.getDescription()
            );
        }

        return result;
    }

    /**
     * Синхронизирует заказы Karwa со всеми игроками
     * в Верхнем мире.
     *
     * Все ожидающие заказы отправляются водителям.
     * Собственный заказ игрока не показывается ему
     * в списке доступных заказов.
     */
    public static void syncKarwa(ServerPlayer sourcePlayer) {
        if (sourcePlayer == null
                || sourcePlayer.getServer() == null) {
            return;
        }

        KarwaSavedData data = KarwaSavedData.get(sourcePlayer);

        for (ServerPlayer targetPlayer :
                sourcePlayer.getServer()
                        .getPlayerList()
                        .getPlayers()) {

            if (!targetPlayer.level.dimension().equals(Level.OVERWORLD)) {
                continue;
            }

            Map<Long, KarwaOrder> visibleOrders =
                    new LinkedHashMap<>();

            List<KarwaOrder> waitingOrders =
                    new ArrayList<>(data.getWaitingOrders());

            // Новые заказы отображаются первыми.
            waitingOrders.sort(
                    Comparator.comparingLong(KarwaOrder::getId)
                            .reversed()
            );

            for (KarwaOrder order : waitingOrders) {

                // Не показываем пассажиру его собственный заказ
                // в списке заказов для водителей.
                if (order.getPassengerId().equals(
                        targetPlayer.getUUID()
                )) {
                    continue;
                }

                visibleOrders.put(order.getId(), order);
            }

            // Добавляем личные активные заказы пассажира
            // или водителя.
            for (KarwaOrder order :
                    data.getOrdersForPlayer(targetPlayer.getUUID())) {

                visibleOrders.put(order.getId(), order);
            }

            List<KarwaOrderView> views = new ArrayList<>();

            for (KarwaOrder order : visibleOrders.values()) {
                views.add(new KarwaOrderView(
                        order.getId(),

                        order.getPassengerName(),
                        order.getDriverName(),
                        order.getDriverPlate(),

                        order.getPickupX(),
                        order.getPickupY(),
                        order.getPickupZ(),

                        order.getDestinationX(),
                        order.getDestinationY(),
                        order.getDestinationZ(),

                        order.getDistance(),
                        order.getFare(),

                        order.getStatus().name(),

                        order.getDriverX(),
                        order.getDriverY(),
                        order.getDriverZ(),
                        order.hasDriverPosition()
                ));
            }

            CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> targetPlayer),
                    new KarwaSyncPacket(views)
            );
        }
    }
}
