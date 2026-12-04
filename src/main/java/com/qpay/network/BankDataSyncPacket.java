
package com.qpay.network;

import com.qpay.client.ClientBankData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class BankDataSyncPacket {

    private final String accountNumber;
    private final long balance;
    private final String cardType;
    private final List<String> transactions;

    public BankDataSyncPacket(
            String accountNumber,
            long balance,
            String cardType
    ) {
        this(accountNumber, balance, cardType, new ArrayList<>());
    }

    public BankDataSyncPacket(
            String accountNumber,
            long balance,
            String cardType,
            List<String> transactions
    ) {
        this.accountNumber = accountNumber;
        this.balance = balance;
        this.cardType = cardType;

        this.transactions = transactions == null
                ? new ArrayList<>()
                : new ArrayList<>(transactions);
    }

    public static void encode(
            BankDataSyncPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeUtf(packet.accountNumber);
        buffer.writeLong(packet.balance);
        buffer.writeUtf(packet.cardType);

        buffer.writeVarInt(packet.transactions.size());

        for (String transaction : packet.transactions) {
            buffer.writeUtf(transaction);
        }
    }

    public static BankDataSyncPacket decode(FriendlyByteBuf buffer) {
        String accountNumber = buffer.readUtf();
        long balance = buffer.readLong();
        String cardType = buffer.readUtf();

        int transactionCount = buffer.readVarInt();

        if (transactionCount < 0 || transactionCount > 100) {
            throw new IllegalArgumentException(
                    "Invalid transaction count: " + transactionCount
            );
        }

        List<String> transactions = new ArrayList<>();

        for (int i = 0; i < transactionCount; i++) {
            transactions.add(buffer.readUtf());
        }

        return new BankDataSyncPacket(
                accountNumber,
                balance,
                cardType,
                transactions
        );
    }

    public static void handle(
            BankDataSyncPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT,
                        () -> () -> ClientBankData.set(
                                packet.accountNumber,
                                packet.balance,
                                packet.cardType,
                                packet.transactions
                        )
                )
        );

        context.setPacketHandled(true);
    }
}
