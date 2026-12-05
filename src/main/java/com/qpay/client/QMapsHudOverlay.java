
package com.qpay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = "qpay",
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class QMapsHudOverlay {

    private QMapsHudOverlay() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            QMapsNavigation.clientTick();
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!QMapsNavigation.hasRoute()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();

        int screenWidth = minecraft.getWindow().getGuiScaledWidth();

        String instruction = QMapsNavigation.getInstruction();
        String roadName = QMapsNavigation.getCurrentRoadName();
        String distance = QMapsNavigation.getDistanceText();

        int boxWidth = Math.min(260, screenWidth - 20);
        int boxLeft = (screenWidth - boxWidth) / 2;
        int boxTop = 8;

        int background = 0xDD171B22;

        fill(
                poseStack,
                boxLeft,
                boxTop,
                boxLeft + boxWidth,
                boxTop + 48,
                background
        );

        fill(
                poseStack,
                boxLeft,
                boxTop,
                boxLeft + 3,
                boxTop + 48,
                0xFF35B96B
        );

        String title = instruction;
        String road = roadName.isBlank()
                ? "Маршрут"
                : roadName;

        minecraft.font.draw(
                poseStack,
                Component.literal(title),
                boxLeft + 10,
                boxTop + 8,
                0xFFFFFFFF
        );

        minecraft.font.draw(
                poseStack,
                Component.literal(road),
                boxLeft + 10,
                boxTop + 23,
                0xFFB8C6D9
        );

        minecraft.font.draw(
                poseStack,
                Component.literal(distance),
                boxLeft + boxWidth - minecraft.font.width(distance) - 10,
                boxTop + 23,
                0xFF72E69A
        );
    }

    private static void fill(
            PoseStack poseStack,
            int left,
            int top,
            int right,
            int bottom,
            int color
    ) {
        net.minecraft.client.gui.GuiComponent.fill(
                poseStack,
                left,
                top,
                right,
                bottom,
                color
        );
    }
}
