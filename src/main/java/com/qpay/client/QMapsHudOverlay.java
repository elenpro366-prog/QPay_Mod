
package com.qpay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.qpay.client.QMapsRoutePlanner.Route;
import com.qpay.client.QMapsRoutePlanner.RoutePoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(
        modid = "qpay",
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class QMapsHudOverlay {

    private static final int MINI_SIZE = 104;
    private static final int MINI_PADDING = 5;
    private static final double MINI_RADIUS_BLOCKS = 30.0;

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

        if (minecraft.level == null
                || minecraft.player.level.dimension()
                != net.minecraft.world.level.Level.OVERWORLD) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        int screenWidth = minecraft.getWindow().getGuiScaledWidth();

        int miniLeft = screenWidth - MINI_SIZE - 8;
        int miniTop = 8;

        int instructionLeft = 8;
        int instructionTop = 8;
        int instructionWidth = Math.max(
                110,
                miniLeft - instructionLeft - 8
        );

        drawInstructionPanel(
                poseStack,
                minecraft,
                instructionLeft,
                instructionTop,
                instructionWidth
        );

        drawMiniMap(
                poseStack,
                minecraft,
                miniLeft,
                miniTop
        );
    }

    private static void drawInstructionPanel(
            PoseStack poseStack,
            Minecraft minecraft,
            int left,
            int top,
            int width
    ) {
        String instruction = QMapsNavigation.getInstruction();
        String roadName = QMapsNavigation.getCurrentRoadName();
        String distance = QMapsNavigation.getDistanceText();

        int height = 48;

        fill(poseStack, left, top, left + width, top + height, 0xDD171B22);
        fill(poseStack, left, top, left + 3, top + height, 0xFF35B96B);

        minecraft.font.draw(
                poseStack,
                Component.literal(instruction),
                left + 10,
                top + 8,
                0xFFFFFFFF
        );

        String road = roadName.isBlank() ? "Маршрут" : roadName;

        minecraft.font.draw(
                poseStack,
                Component.literal(road),
                left + 10,
                top + 23,
                0xFFB8C6D9
        );

        int distanceX = left + width
                - minecraft.font.width(distance) - 8;

        if (distanceX > left + 10 + minecraft.font.width(road) + 5) {
            minecraft.font.draw(
                    poseStack,
                    Component.literal(distance),
                    distanceX,
                    top + 23,
                    0xFF72E69A
            );
        }
    }

    private static void drawMiniMap(
            PoseStack poseStack,
            Minecraft minecraft,
            int left,
            int top
    ) {
        int right = left + MINI_SIZE;
        int bottom = top + MINI_SIZE;

        fill(poseStack, left - 2, top - 2, right + 2, bottom + 2, 0xFF080A0D);
        fill(poseStack, left, top, right, bottom, 0xDD182027);

        int centerX = left + MINI_SIZE / 2;
        int centerY = top + MINI_SIZE / 2;
        int radius = MINI_SIZE / 2 - MINI_PADDING;

        fill(
                poseStack,
                centerX - 1,
                top + MINI_PADDING,
                centerX + 1,
                bottom - MINI_PADDING,
                0x22FFFFFF
        );

        fill(
                poseStack,
                left + MINI_PADDING,
                centerY - 1,
                right - MINI_PADDING,
                centerY + 1,
                0x22FFFFFF
        );

        double playerX = minecraft.player.getX();
        double playerZ = minecraft.player.getZ();

        drawRoads(
                poseStack,
                left,
                top,
                centerX,
                centerY,
                radius,
                playerX,
                playerZ
        );

        drawRoute(
                poseStack,
                left,
                top,
                centerX,
                centerY,
                radius,
                playerX,
                playerZ
        );

        fill(
                poseStack,
                centerX - 4,
                centerY - 4,
                centerX + 5,
                centerY + 5,
                0xFFFFFFFF
        );

        fill(
                poseStack,
                centerX - 2,
                centerY - 2,
                centerX + 3,
                centerY + 3,
                0xFF35E879
        );

        minecraft.font.draw(
                poseStack,
                Component.literal("30 м"),
                left + 4,
                bottom - 11,
                0xFFE0E7EF
        );
    }

    private static void drawRoads(
            PoseStack poseStack,
            int left,
            int top,
            int centerX,
            int centerY,
            int radius,
            double playerX,
            double playerZ
    ) {
        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<net.minecraft.core.BlockPos> points = road.getPoints();

            int color = road.isOneWay()
                    ? 0xFF9AAAB8
                    : 0xFF687887;

            for (int i = 1; i < points.size(); i++) {
                net.minecraft.core.BlockPos first = points.get(i - 1);
                net.minecraft.core.BlockPos second = points.get(i);

                double firstDistance = Math.hypot(
                        first.getX() + 0.5 - playerX,
                        first.getZ() + 0.5 - playerZ
                );

                double secondDistance = Math.hypot(
                        second.getX() + 0.5 - playerX,
                        second.getZ() + 0.5 - playerZ
                );

                if (firstDistance > MINI_RADIUS_BLOCKS * 2
                        && secondDistance > MINI_RADIUS_BLOCKS * 2) {
                    continue;
                }

                int x1 = worldToMiniX(
                        first.getX() + 0.5, centerX, radius, playerX
                );
                int y1 = worldToMiniY(
                        first.getZ() + 0.5, centerY, radius, playerZ
                );
                int x2 = worldToMiniX(
                        second.getX() + 0.5, centerX, radius, playerX
                );
                int y2 = worldToMiniY(
                        second.getZ() + 0.5, centerY, radius, playerZ
                );

                drawMiniLine(
                        poseStack, left, top,
                        x1, y1, x2, y2, color, 1
                );
            }
        }
    }

    private static void drawRoute(
            PoseStack poseStack,
            int left,
            int top,
            int centerX,
            int centerY,
            int radius,
            double playerX,
            double playerZ
    ) {
        Route route = QMapsNavigation.getRoute();

        if (route == null) {
            return;
        }

        List<RoutePoint> points = route.getPoints();

        for (int i = 1; i < points.size(); i++) {
            RoutePoint first = points.get(i - 1);
            RoutePoint second = points.get(i);

            int x1 = worldToMiniX(first.getX(), centerX, radius, playerX);
            int y1 = worldToMiniY(first.getZ(), centerY, radius, playerZ);
            int x2 = worldToMiniX(second.getX(), centerX, radius, playerX);
            int y2 = worldToMiniY(second.getZ(), centerY, radius, playerZ);

            drawMiniLine(
                    poseStack, left, top,
                    x1, y1, x2, y2, 0xFF36E5F0, 2
            );
        }

        if (!points.isEmpty()) {
            RoutePoint destination = points.get(points.size() - 1);

            int destinationX = worldToMiniX(
                    destination.getX(), centerX, radius, playerX
            );

            int destinationY = worldToMiniY(
                    destination.getZ(), centerY, radius, playerZ
            );

            if (isInsideMiniMap(destinationX, destinationY, left, top)) {
                fill(
                        poseStack,
                        destinationX - 3,
                        destinationY - 3,
                        destinationX + 4,
                        destinationY + 4,
                        0xFFFF5555
                );
            }
        }
    }

    private static int worldToMiniX(
            double worldX,
            int centerX,
            int radius,
            double playerX
    ) {
        return centerX + (int) Math.round(
                (worldX - playerX) / MINI_RADIUS_BLOCKS * radius
        );
    }

    private static int worldToMiniY(
            double worldZ,
            int centerY,
            int radius,
            double playerZ
    ) {
        return centerY + (int) Math.round(
                (worldZ - playerZ) / MINI_RADIUS_BLOCKS * radius
        );
    }

    private static boolean isInsideMiniMap(
            int x,
            int y,
            int left,
            int top
    ) {
        return x >= left + MINI_PADDING
                && x <= left + MINI_SIZE - MINI_PADDING
                && y >= top + MINI_PADDING
                && y <= top + MINI_SIZE - MINI_PADDING;
    }

    private static void drawMiniLine(
            PoseStack poseStack,
            int left,
            int top,
            int x1,
            int y1,
            int x2,
            int y2,
            int color,
            int thickness
    ) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);

        if (dx > MINI_SIZE * 3 || dy > MINI_SIZE * 3) {
            return;
        }

        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int error = dx - dy;

        while (true) {
            if (isInsideMiniMap(x1, y1, left, top)) {
                fill(
                        poseStack,
                        x1 - thickness / 2,
                        y1 - thickness / 2,
                        x1 + thickness / 2 + 1,
                        y1 + thickness / 2 + 1,
                        color
                );
            }

            if (x1 == x2 && y1 == y2) {
                break;
            }

            int doubledError = 2 * error;

            if (doubledError > -dy) {
                error -= dy;
                x1 += sx;
            }

            if (doubledError < dx) {
                error += dx;
                y1 += sy;
            }
        }
    }

    private static void fill(
            PoseStack poseStack,
            int left,
            int top,
            int right,
            int bottom,
            int color
    ) {
        GuiComponent.fill(
                poseStack,
                left,
                top,
                right,
                bottom,
                color
        );
    }
}
