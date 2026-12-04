
package com.qpay.network;

import com.qpay.bank.BankSavedData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class BankAdminActionPacket {

    private final String action;
    private final String target;
    private final long amount;
    private final String value;

    public BankAdminActionPacket(
            String action,
            String target,
            long amount,
            String value
    ) {
        this.action = action;
        this.target = target;
        this.amount = amount;
        this.value = value;
    }

    public static void encode(
            BankAdminActionPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeUtf(packet.action);
        buffer.writeUtf(packet.target);
        buffer.writeLong(packet.amount);
        buffer.writeUtf(packet.value);
    }

    public static BankAdminActionPacket decode(FriendlyByteBuf buffer) {
        return new BankAdminActionPacket(
                buffer.readUtf(32),
                buffer.readUtf(64),
                buffer.readLong(),
                buffer.readUtf(256)
        );
    }

    public static void handle(
            BankAdminActionPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() -> {
            ServerPlayer sender = context.getSender();

            if (sender == null) {
                return;
            }

            // Управление счетами доступно только игрокам
            // в творческом режиме.
            if (!sender.isCreative()) {
                QPayNetwork.sendAdminResult(
                        sender,
                        false,
                        "Недостаточно прав",
                        "",
                        0L,
                        ""
                );
                return;
            }

            BankSavedData data =
                    BankSavedData.get(sender.getLevel());

            UUID targetUUID = data.findPlayerUUID(packet.target);

            if ("search".equals(packet.action)) {

                if (targetUUID == null) {
                    QPayNetwork.sendAdminResult(
                            sender,
                            false,
                            "Счёт не найден",
                            "",
                            0L,
                            ""
                    );
                    return;
                }

                BankSavedData.BankAccount account =
                        data.getAccount(targetUUID);

                QPayNetwork.sendAdminResult(
                        sender,
                        true,
                        "Счёт найден",
                        account.getPlayerName()
                                + " / "
                                + account.getAccountNumber(),
                        account.getBalance(),
                        account.getCardType()
                );

                return;
            }

            if (targetUUID == null) {
                QPayNetwork.sendAdminResult(
                        sender,
                        false,
                        "Сначала найдите существующий счёт",
                        "",
                        0L,
                        ""
                );
                return;
            }

            if ("balance".equals(packet.action)) {

                if (packet.amount == 0L) {
                    QPayNetwork.sendAdminResult(
                            sender,
                            false,
                            "Сумма не может быть равна нулю",
                            "",
                            0L,
                            ""
                    );
                    return;
                }

                boolean success = data.changeBalance(
                        targetUUID,
                        packet.amount,
                        "QPay Creative: " + packet.value,
                        sender.getLevel().getDayTime()
                );

                if (!success) {
                    QPayNetwork.sendAdminResult(
                            sender,
                            false,
                            "Операция невозможна: проверьте сумму и баланс",
                            "",
                            0L,
                            ""
                    );
                    return;
                }

                BankSavedData.BankAccount account =
                        data.getAccount(targetUUID);

                QPayNetwork.sendAdminResult(
                        sender,
                        true,
                        "Баланс успешно изменён",
                        account.getPlayerName()
                                + " / "
                                + account.getAccountNumber(),
                        account.getBalance(),
                        account.getCardType()
                );

                return;
            }

            if ("card".equals(packet.action)) {

                boolean success = data.setCardType(
                        targetUUID,
                        packet.value
                );

                if (!success) {
                    QPayNetwork.sendAdminResult(
                            sender,
                            false,
                            "Не удалось изменить карту",
                            "",
                            0L,
                            ""
                    );
                    return;
                }

                BankSavedData.BankAccount account =
                        data.getAccount(targetUUID);

                QPayNetwork.sendAdminResult(
                        sender,
                        true,
                        "Тип карты изменён",
                        account.getPlayerName()
                                + " / "
                                + account.getAccountNumber(),
                        account.getBalance(),
                        account.getCardType()
                );

                return;
            }

            QPayNetwork.sendAdminResult(
                    sender,
                    false,
                    "Неизвестная операция",
                    "",
                    0L,
                    ""
            );
        });

        context.setPacketHandled(true);
    }
}
