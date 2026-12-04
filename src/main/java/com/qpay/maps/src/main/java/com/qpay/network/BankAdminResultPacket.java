
package com.qpay.network;

import com.qpay.client.ClientBankAdminData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class BankAdminResultPacket {

    private final boolean success;
    private final String message;
    private final String playerInfo;
    private final long balance;
    private final String cardType;

    public BankAdminResultPacket(
            boolean success,
            String message,
            String playerInfo,
            long balance,
            String cardType
    ) {
        this.success = success;
        this.message = message;
        this.playerInfo = playerInfo;
        this.balance = balance;
        this.cardType = cardType;
    }

    public static void encode(
            BankAdminResultPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeBoolean(packet.success);
        buffer.writeUtf(packet.message);
        buffer.writeUtf(packet.playerInfo);
        buffer.writeLong(packet.balance);
        buffer.writeUtf(packet.cardType);
    }

    public static BankAdminResultPacket decode(FriendlyByteBuf buffer) {
        return new BankAdminResultPacket(
                buffer.readBoolean(),
                buffer.readUtf(256),
                buffer.readUtf(128),
                buffer.readLong(),
                buffer.readUtf(64)
        );
    }

    public static void handle(
            BankAdminResultPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT,
                        () -> () -> ClientBankAdminData.set(
                                packet.success,
                                packet.message,
                                packet.playerInfo,
                                packet.balance,
                                packet.cardType
                        )
                )
        );

        context.setPacketHandled(true);
    }
}
