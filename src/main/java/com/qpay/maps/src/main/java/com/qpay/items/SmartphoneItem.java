
package com.qpay.items;

import com.qpay.bank.BankSavedData;
import com.qpay.client.ClientScreens;
import com.qpay.network.QPayNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

public class SmartphoneItem extends Item {

    private final boolean creative;

    public SmartphoneItem(Properties properties, boolean creative) {
        super(properties);
        this.creative = creative;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        if (level.isClientSide) {

            DistExecutor.unsafeRunWhenOn(
                    Dist.CLIENT,
                    () -> () -> ClientScreens.open(creative)
            );

        } else if (player instanceof ServerPlayer serverPlayer) {

            BankSavedData data = BankSavedData.get(
                    serverPlayer.getLevel()
            );

            BankSavedData.BankAccount account =
                    data.getOrCreateAccount(
                            serverPlayer.getUUID(),
                            serverPlayer.getGameProfile().getName()
                    );

            QPayNetwork.sendBankData(
                    serverPlayer,
                    account.getAccountNumber(),
                    account.getBalance(),
                    account.getCardType(),
                    QPayNetwork.formatTransactions(account)
            );
        }

        return InteractionResultHolder.sidedSuccess(
                stack,
                level.isClientSide
        );
    }
}
