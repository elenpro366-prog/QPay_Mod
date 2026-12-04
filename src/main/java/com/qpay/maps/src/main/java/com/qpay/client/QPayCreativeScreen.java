
package com.qpay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.qpay.network.QPayNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class QPayCreativeScreen extends Screen {

    private EditBox targetField;
    private EditBox amountField;
    private EditBox commentField;
    private EditBox cardField;

    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;

    public QPayCreativeScreen() {
        super(Component.literal("QPay Creative"));
    }

    @Override
    protected void init() {
        clearWidgets();

        panelWidth = Math.min(290, width - 20);
        panelHeight = Math.min(350, height - 20);

        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;

        int fieldWidth = panelWidth - 30;
        int fieldX = panelX + 15;
        int y = panelY + 55;

        targetField = new EditBox(
                font,
                fieldX,
                y,
                fieldWidth,
                20,
                Component.literal("Игрок или номер счёта")
        );
        targetField.setMaxLength(64);
        targetField.setSuggestion("Имя игрока / XXXX-XXXX");
        addRenderableWidget(targetField);

        addRenderableWidget(new Button(
                fieldX,
                y + 24,
                fieldWidth,
                20,
                Component.literal("Найти счёт"),
                button -> searchAccount()
        ));

        amountField = new EditBox(
                font,
                fieldX,
                y + 53,
                fieldWidth,
                20,
                Component.literal("Сумма")
        );
        amountField.setMaxLength(18);
        amountField.setSuggestion("Сумма в рублях");
        addRenderableWidget(amountField);

        commentField = new EditBox(
                font,
                fieldX,
                y + 78,
                fieldWidth,
                20,
                Component.literal("Комментарий")
        );
        commentField.setMaxLength(80);
        commentField.setSuggestion("Причина операции");
        addRenderableWidget(commentField);

        int buttonWidth = (fieldWidth - 5) / 2;

        addRenderableWidget(new Button(
                fieldX,
                y + 105,
                buttonWidth,
                20,
                Component.literal("+ Пополнить"),
                button -> changeBalance(true)
        ));

        addRenderableWidget(new Button(
                fieldX + buttonWidth + 5,
                y + 105,
                buttonWidth,
                20,
                Component.literal("- Списать"),
                button -> changeBalance(false)
        ));

        cardField = new EditBox(
                font,
                fieldX,
                y + 132,
                fieldWidth,
                20,
                Component.literal("Тип карты")
        );
        cardField.setMaxLength(32);
        cardField.setSuggestion("Например: Gold");
        addRenderableWidget(cardField);

        addRenderableWidget(new Button(
                fieldX,
                y + 158,
                fieldWidth,
                20,
                Component.literal("Изменить тип карты"),
                button -> changeCardType()
        ));

        addRenderableWidget(new Button(
                fieldX,
                y + 185,
                fieldWidth,
                20,
                Component.literal("Назад"),
                button -> Minecraft.getInstance().setScreen(
                        new SmartphoneScreen(true)
                )
        ));
    }

    private void searchAccount() {
        String target = targetField.getValue().trim();

        if (target.isEmpty()) {
            return;
        }

        ClientBankAdminData.reset();

        QPayNetwork.sendAdminAction(
                "search",
                target,
                0L,
                ""
        );
    }

    private void changeBalance(boolean deposit) {
        String target = targetField.getValue().trim();
        String amountText = amountField.getValue().trim();
        String comment = commentField.getValue().trim();

        if (target.isEmpty() || amountText.isEmpty()) {
            return;
        }

        if (comment.isEmpty()) {
            comment = deposit
                    ? "Пополнение счёта"
                    : "Списание средств";
        }

        try {
            long amount = Long.parseLong(amountText);

            if (amount <= 0L) {
                return;
            }

            if (!deposit) {
                amount = Math.negateExact(amount);
            }

            ClientBankAdminData.reset();

            QPayNetwork.sendAdminAction(
                    "balance",
                    target,
                    amount,
                    comment
            );

        } catch (NumberFormatException | ArithmeticException exception) {
            // Некорректная или слишком большая сумма.
        }
    }

    private void changeCardType() {
        String target = targetField.getValue().trim();
        String cardType = cardField.getValue().trim();

        if (target.isEmpty() || cardType.isEmpty()) {
            return;
        }

        ClientBankAdminData.reset();

        QPayNetwork.sendAdminAction(
                "card",
                target,
                0L,
                cardType
        );
    }

    @Override
    public void render(
            PoseStack poseStack,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        renderBackground(poseStack);

        panelWidth = Math.min(290, width - 20);
        panelHeight = Math.min(350, height - 20);

        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;

        fill(
                poseStack,
                panelX,
                panelY,
                panelX + panelWidth,
                panelY + panelHeight,
                0xFF202027
        );

        fill(
                poseStack,
                panelX + 3,
                panelY + 3,
                panelX + panelWidth - 3,
                panelY + 35,
                0xFF8C218C
        );

        drawCenteredString(
                poseStack,
                font,
                "QPay Creative",
                width / 2,
                panelY + 14,
                0xFFFFFFFF
        );

        drawString(
                poseStack,
                font,
                "ПОИСК И УПРАВЛЕНИЕ СЧЁТАМИ",
                panelX + 15,
                panelY + 42,
                0xFFCCCCCC
        );

        drawString(
                poseStack,
                font,
                "РЕЗУЛЬТАТ:",
                panelX + 15,
                panelY + 267,
                0xFFFFFFFF
        );

        drawString(
                poseStack,
                font,
                ClientBankAdminData.getMessage(),
                panelX + 15,
                panelY + 280,
                ClientBankAdminData.isSuccess()
                        ? 0xFF55DD77
                        : 0xFFFF7777
        );

        String info = ClientBankAdminData.getPlayerInfo();

        if (!info.isEmpty()) {
            drawString(
                    poseStack,
                    font,
                    info,
                    panelX + 15,
                    panelY + 294,
                    0xFFFFFFFF
            );

            drawString(
                    poseStack,
                    font,
                    "Баланс: " + ClientBankAdminData.getBalance() + " ₽",
                    panelX + 15,
                    panelY + 307,
                    0xFFFFFFFF
            );

            drawString(
                    poseStack,
                    font,
                    "Карта: " + ClientBankAdminData.getCardType(),
                    panelX + 15,
                    panelY + 320,
                    0xFFCCCCCC
            );
        }

        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(
            int keyCode,
            int scanCode,
            int modifiers
    ) {
        if (keyCode == 256) {
            Minecraft.getInstance().setScreen(
                    new SmartphoneScreen(true)
            );
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
