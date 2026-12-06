
package com.qpay.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.qpay.client.ClientKarwaData.KarwaOrderView;
import com.qpay.karwa.KarwaSavedData.OrderStatus;
import com.qpay.network.KarwaActionPacket;
import com.qpay.network.QPayNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.List;

@Mod.EventBusSubscriber(
        modid = "qpay",
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class KarwaPhoneApp {

    private static final int MAP_TEXTURE_SIZE = 128;

    private static final int PICKUP_MODE = 0;
    private static final int DESTINATION_MODE = 1;

    private static NativeImage mapImage;
    private static DynamicTexture mapTexture;
    private static ResourceLocation mapTextureLocation;

    private static double mapCenterX;
    private static double mapCenterZ;
    private static double mapZoom = 3.0D;

    private static boolean mapInitialized;
    private static boolean appOpen;

    private static int mapX;
    private static int mapY;
    private static int mapWidth;
    private static int mapHeight;

    private static boolean mapDragging;
    private static boolean mapWasDragged;
    private static double lastMouseX;
    private static double lastMouseY;

    private static int mapUpdateTicks;

    private static int selectionMode = PICKUP_MODE;

    private static double pickupX;
    private static double pickupZ;
    private static double destinationX;
    private static double destinationZ;

    private static boolean pickupSelected;
    private static boolean destinationSelected;

    private static String plate = "";
    private static String notice = "";

    private static boolean plateFocus;
    private static int syncTicks;

    private KarwaPhoneApp() {
    }

    public static void onOpen() {
        appOpen = true;

        notice = "";
        plateFocus = false;
        mapDragging = false;

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player != null && !mapInitialized) {
            mapCenterX = minecraft.player.getX();
            mapCenterZ = minecraft.player.getZ();
            mapInitialized = true;
        }

        if (mapTexture == null) {
            createMapTexture();
        }

        QPayNetwork.requestQMapsSync();
        QPayNetwork.sendKarwaAction(KarwaActionPacket.requestSync());

        updateMapTexture();
    }

    public static void onClose() {
        appOpen = false;
        plateFocus = false;
        mapDragging = false;
        releaseMapTexture();
    }

    public static void tick() {
        if (!appOpen) {
            return;
        }

        if (++syncTicks >= 40) {
            syncTicks = 0;
            QPayNetwork.sendKarwaAction(
                    KarwaActionPacket.requestSync()
            );
        }

        if (++mapUpdateTicks >= 20) {
            mapUpdateTicks = 0;
            updateMapTexture();
        }

        updateMapDragging();
    }

    private static void createMapTexture() {
        releaseMapTexture();

        mapImage = new NativeImage(
                MAP_TEXTURE_SIZE,
                MAP_TEXTURE_SIZE,
                false
        );

        mapTexture = new DynamicTexture(mapImage);

        mapTextureLocation = Minecraft.getInstance()
                .getTextureManager()
                .register("qpay_karwa_map", mapTexture);
    }

    private static void releaseMapTexture() {
        if (mapTextureLocation != null) {
            Minecraft.getInstance()
                    .getTextureManager()
                    .release(mapTextureLocation);
        }

        mapTextureLocation = null;
        mapTexture = null;
        mapImage = null;
    }

    private static void updateMapTexture() {
        Minecraft minecraft = Minecraft.getInstance();

        Level level = minecraft.level;

        if (level == null || mapImage == null || mapTexture == null) {
            return;
        }

        if (level.dimension() != Level.OVERWORLD) {
            for (int z = 0; z < MAP_TEXTURE_SIZE; z++) {
                for (int x = 0; x < MAP_TEXTURE_SIZE; x++) {
                    setMapPixel(x, z, 45, 45, 50);
                }
            }

            mapTexture.upload();
            return;
        }

        for (int z = 0; z < MAP_TEXTURE_SIZE; z++) {
            for (int x = 0; x < MAP_TEXTURE_SIZE; x++) {

                int worldX = (int) Math.floor(
                        mapCenterX
                                + (x + 0.5D - MAP_TEXTURE_SIZE / 2.0D)
                                * mapZoom
                );

                int worldZ = (int) Math.floor(
                        mapCenterZ
                                + (z + 0.5D - MAP_TEXTURE_SIZE / 2.0D)
                                * mapZoom
                );

                BlockPos check = new BlockPos(
                        worldX,
                        level.getMinBuildHeight(),
                        worldZ
                );

                if (!level.hasChunkAt(check)) {
                    setMapPixel(x, z, 48, 48, 53);
                    continue;
                }

                int surfaceY = level.getHeight(
                        Heightmap.Types.WORLD_SURFACE,
                        worldX,
                        worldZ
                ) - 1;

                BlockPos surface = new BlockPos(
                        worldX,
                        surfaceY,
                        worldZ
                );

                int color = level.getBlockState(surface)
                        .getMapColor(level, surface)
                        .col;

                setMapPixel(
                        x,
                        z,
                        (color >> 16) & 255,
                        (color >> 8) & 255,
                        color & 255
                );
            }
        }

        mapTexture.upload();
    }

    private static void setMapPixel(
            int x,
            int y,
            int red,
            int green,
            int blue
    ) {
        int color = 0xFF000000
                | (blue & 255) << 16
                | (green & 255) << 8
                | (red & 255);

        mapImage.setPixelRGBA(x, y, color);
    }

    private static double worldToScreenX(double worldX) {
        return mapX + mapWidth / 2.0D
                + (worldX - mapCenterX) / mapZoom
                * mapWidth / MAP_TEXTURE_SIZE;
    }

    private static double worldToScreenZ(double worldZ) {
        return mapY + mapHeight / 2.0D
                + (worldZ - mapCenterZ) / mapZoom
                * mapHeight / MAP_TEXTURE_SIZE;
    }

    private static double screenToWorldX(double screenX) {
        return mapCenterX
                + (screenX - (mapX + mapWidth / 2.0D))
                * mapZoom * MAP_TEXTURE_SIZE
                / Math.max(1, mapWidth);
    }

    private static double screenToWorldZ(double screenY) {
        return mapCenterZ
                + (screenY - (mapY + mapHeight / 2.0D))
                * mapZoom * MAP_TEXTURE_SIZE
                / Math.max(1, mapHeight);
    }

    private static boolean insideMap(
            double mouseX,
            double mouseY
                ) {
        return mouseX >= mapX
                && mouseX <= mapX + mapWidth
                && mouseY >= mapY
                && mouseY <= mapY + mapHeight;
    }

    private static void updateMapDragging() {
        if (!mapDragging) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        long window = minecraft.getWindow().getWindow();

        boolean pressed = GLFW.glfwGetMouseButton(
                window,
                GLFW.GLFW_MOUSE_BUTTON_LEFT
        ) == GLFW.GLFW_PRESS;

        double mouseX = getScaledMouseX();
        double mouseY = getScaledMouseY();

        if (pressed) {
            double dx = mouseX - lastMouseX;
            double dy = mouseY - lastMouseY;

            if (Math.abs(dx) > 0.5D || Math.abs(dy) > 0.5D) {
                if (Math.abs(mouseX - lastMouseX) > 1.5D
                        || Math.abs(mouseY - lastMouseY) > 1.5D) {
                    mapWasDragged = true;
                }

                mapCenterX -= dx * mapZoom
                        * MAP_TEXTURE_SIZE
                        / Math.max(1, mapWidth);

                mapCenterZ -= dy * mapZoom
                        * MAP_TEXTURE_SIZE
                        / Math.max(1, mapHeight);

                lastMouseX = mouseX;
                lastMouseY = mouseY;

                mapUpdateTicks = 20;
            }

            return;
        }

        if (!mapWasDragged && insideMap(mouseX, mouseY)) {
            selectMapPoint(mouseX, mouseY);
        }

        mapDragging = false;
        mapWasDragged = false;
    }

    private static double getScaledMouseX() {
        Minecraft minecraft = Minecraft.getInstance();

        return minecraft.mouseHandler.xpos()
                * minecraft.getWindow().getGuiScaledWidth()
                / minecraft.getWindow().getScreenWidth();
    }

    private static double getScaledMouseY() {
        Minecraft minecraft = Minecraft.getInstance();

        return minecraft.mouseHandler.ypos()
                * minecraft.getWindow().getGuiScaledHeight()
                / minecraft.getWindow().getScreenHeight();
    }

    public static boolean handleMouseScroll(
            double mouseX,
            double mouseY,
            double delta
    ) {
        if (!appOpen || mapWidth <= 0 || mapHeight <= 0
                || !insideMap(mouseX, mouseY)) {
            return false;
        }

        mapZoom *= delta > 0.0D ? 0.8D : 1.25D;
        mapZoom = Math.max(0.05D, Math.min(32.0D, mapZoom));

        mapUpdateTicks = 0;
        updateMapTexture();
        return true;
    }

    @SubscribeEvent
    public static void onMouseScroll(
            InputEvent.MouseScrollingEvent event
    ) {
        if (handleMouseScroll(
                getScaledMouseX(),
                getScaledMouseY(),
                event.getScrollDelta()
        )) {
            event.setCanceled(true);
        }
    }

    private static void selectMapPoint(
            double mouseX,
            double mouseY
    ) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            notice = "Карта доступна только в Верхнем мире";
            return;
        }

        double worldX = screenToWorldX(mouseX);
        double worldZ = screenToWorldZ(mouseY);

        if (selectionMode == PICKUP_MODE) {
            pickupX = worldX;
            pickupZ = worldZ;
            pickupSelected = true;

            notice = "Точка посадки выбрана";
        } else {
            destinationX = worldX;
            destinationZ = worldZ;
            destinationSelected = true;

            notice = "Точка высадки выбрана";
        }
    }

    private static QMapsRoutePlanner.Route getPreviewRoute() {
        if (!pickupSelected || !destinationSelected) {
            return null;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            return null;
        }

        return QMapsRoutePlanner.findRoute(
                ClientQMapsData.getRoads(),
                ClientQMapsData.getIntersections(),
                pickupX,
                pickupZ,
                destinationX,
                destinationZ
        );
    }

    private static long calculateFare(double distance) {
        return 8L + Math.max(
                0L,
                (long) Math.ceil(distance / 30.0D)
        );
    }

    public static void render(
            PoseStack pose,
            Font font,
            int sx,
            int sy,
            int sw,
            int sh,
            boolean driver
    ) {
        int x = sx + 8;
        int w = sw - 16;
        int y = sy + 91;

        if (driver) {
            renderDriver(pose, font, x, y, w);
        } else {
            renderPassenger(pose, font, x, y, w);
        }

        if (!notice.isEmpty()) {
            int by = sy + sh - 25;

            GuiComponent.fill(
                    pose,
                    x,
                    by - 13,
                    x + w,
                    by + 2,
                    0xDD202020
            );

            font.draw(
                    pose,
                    fit(font, notice, w - 8),
                    x + 4,
                    by - 10,
                    0xFFFFD36A
            );
        }
    }

    private static void renderPassenger(
            PoseStack pose,
            Font font,
            int x,
            int y,
            int w
    ) {
        KarwaOrderView order = passengerOrder();

        if (order != null) {
            line(pose, font, x, y,
                    "Заказ #" + order.id, 0xFFFFFFFF);

            line(pose, font, x, y + 15,
                    "Статус: " + status(order.status),
                    0xFFFFD36A);

            line(pose, font, x, y + 30,
                    "Стоимость: " + order.fare + " ₽",
                    0xFF7DE0A0);

            line(pose, font, x, y + 45,
                    "Водитель: " + dash(order.driverName),
                    0xFFFFFFFF);

            line(pose, font, x, y + 60,
                    "Автомобиль: " + dash(order.driverPlate),
                    0xFFCCCCCC);

            line(pose, font, x, y + 75,
                    "Посадка: "
                            + coordinate(order.pickupX)
                            + ", "
                            + coordinate(order.pickupZ),
                    0xFFCCCCCC);

            line(pose, font, x, y + 90,
                    "Высадка: "
                            + coordinate(order.destinationX)
                            + ", "
                            + coordinate(order.destinationZ),
                    0xFFCCCCCC);

            if (order.hasDriverPosition) {
                line(pose, font, x, y + 105,
                        "Водитель: "
                                + coordinate(order.driverX)
                                + ", "
                                + coordinate(order.driverZ),
                        0xFF80D8FF);
            }

            if (cancellable(order.status)) {
                button(
                        pose, font,
                        x, y + 127,
                        w, 18,
                        "ОТМЕНИТЬ ЗАКАЗ",
                        0xFF963C3C
                );
            }

            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null
                || minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            line(pose, font, x, y,
                    "Karwa доступен только в Верхнем мире",
                    0xFFFF7777);
            return;
                    }

        line(
                pose, font, x, y,
                "Выберите точки поездки:",
                0xFFFFFFFF
        );

        int tabY = y + 17;
        int tabGap = 3;
        int tabWidth = (w - tabGap) / 2;

        button(
                pose, font,
                x, tabY,
                tabWidth, 14,
                "ПОСАДКА",
                selectionMode == PICKUP_MODE
                        ? 0xFF287B55
                        : 0xFF454B55
        );

        button(
                pose, font,
                x + tabWidth + tabGap, tabY,
                tabWidth, 14,
                "ВЫСАДКА",
                selectionMode == DESTINATION_MODE
                        ? 0xFF287B55
                        : 0xFF454B55
        );

        mapX = x;
        mapY = y + 34;
        mapWidth = w;
        mapHeight = 78;

        drawKarwaMap(pose, font);

        line(
                pose, font, x, y + 115,
                "Посадка: " + pointText(pickupSelected, pickupX, pickupZ),
                pickupSelected ? 0xFF75D99A : 0xFFAAAAAA
        );

        line(
                pose, font, x, y + 128,
                "Высадка: " + pointText(destinationSelected, destinationX, destinationZ),
                destinationSelected ? 0xFFFFA0A0 : 0xFFAAAAAA
        );

        QMapsRoutePlanner.Route route = getPreviewRoute();

        if (!pickupSelected || !destinationSelected) {
            line(
                    pose, font, x, y + 141,
                    "Выберите обе точки на карте",
                    0xFFCCCCCC
            );
        } else if (route == null) {
            line(
                    pose, font, x, y + 141,
                    "Маршрут не найден",
                    0xFFFF7777
            );
        } else {
            line(
                    pose, font, x, y + 141,
                    "Цена: " + calculateFare(route.getDistance())
                            + " ₽ • "
                            + Math.round(route.getDistance())
                            + " блоков",
                    0xFF7DE0A0
            );
        }

        button(
                pose, font,
                x, y + 155,
                w, 18,
                "ЗАКАЗАТЬ ПОЕЗДКУ",
                route != null
                        ? 0xFF287B55
                        : 0xFF454B55
        );
    }

    private static void drawKarwaMap(
            PoseStack pose,
            Font font
    ) {
        Minecraft minecraft = Minecraft.getInstance();

        GuiComponent.fill(
                pose,
                mapX - 1,
                mapY - 1,
                mapX + mapWidth + 1,
                mapY + mapHeight + 1,
                0xFF080808
        );

        if (mapTextureLocation != null) {
            RenderSystem.setShaderTexture(0, mapTextureLocation);

            GuiComponent.blit(
                    pose,
                    mapX,
                    mapY,
                    0,
                    0,
                    mapWidth,
                    mapHeight,
                    MAP_TEXTURE_SIZE,
                    MAP_TEXTURE_SIZE,
                    MAP_TEXTURE_SIZE,
                    MAP_TEXTURE_SIZE
            );
        }

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            drawCentered(
                    pose,
                    font,
                    "Только Верхний мир",
                    mapX + mapWidth / 2,
                    mapY + mapHeight / 2,
                    0xFFFFFFFF
            );
            return;
        }

        for (ClientQMapsData.RoadView road
                : ClientQMapsData.getRoads()) {

            List<BlockPos> points = road.getPoints();

            for (int i = 1; i < points.size(); i++) {
                BlockPos a = points.get(i - 1);
                BlockPos b = points.get(i);

                drawMapLine(
                        pose,
                        (int) worldToScreenX(a.getX() + 0.5D),
                        (int) worldToScreenZ(a.getZ() + 0.5D),
                        (int) worldToScreenX(b.getX() + 0.5D),
                        (int) worldToScreenZ(b.getZ() + 0.5D),
                        0xFFFFD34D,
                        2
                );
            }
        }

        QMapsRoutePlanner.Route route = getPreviewRoute();

        if (route != null) {
            List<QMapsRoutePlanner.RoutePoint> points =
                    route.getPoints();

            for (int i = 1; i < points.size(); i++) {
                QMapsRoutePlanner.RoutePoint a =
                        points.get(i - 1);

                QMapsRoutePlanner.RoutePoint b =
                        points.get(i);

                drawMapLine(
                        pose,
                        (int) worldToScreenX(a.getX()),
                        (int) worldToScreenZ(a.getZ()),
                        (int) worldToScreenX(b.getX()),
                        (int) worldToScreenZ(b.getZ()),
                        0xFF31E9F4,
                        2
                );
            }
        }

        for (BlockPos point : ClientQMapsData.getIntersections()) {
            int px = (int) worldToScreenX(point.getX() + 0.5D);
            int py = (int) worldToScreenZ(point.getZ() + 0.5D);

            if (insideMap(px, py)) {
                GuiComponent.fill(
                        pose,
                        px - 2,
                        py - 2,
                        px + 3,
                        py + 3,
                        0xFFFFF3A0
                );
            }
        }

        for (ClientQMapsData.MapObjectView object
                : ClientQMapsData.getMapObjects()) {

            BlockPos position = object.getPosition();

            int px = (int) worldToScreenX(position.getX() + 0.5D);
            int py = (int) worldToScreenZ(position.getZ() + 0.5D);

            if (!insideMap(px, py)) {
                continue;
            }

            GuiComponent.fill(
                    pose,
                    px - 3,
                    py - 3,
                    px + 4,
                    py + 4,
                    0xFFFFFFFF
            );
        }

        if (pickupSelected) {
            drawMarker(
                    pose,
                    worldToScreenX(pickupX),
                    worldToScreenZ(pickupZ),
                    0xFF35E879
            );
        }

        if (destinationSelected) {
            drawMarker(
                    pose,
                    worldToScreenX(destinationX),
                    worldToScreenZ(destinationZ),
                    0xFFFF5555
            );
        }

        if (minecraft.player != null) {
            int playerX = (int) worldToScreenX(
                    minecraft.player.getX()
            );

            int playerZ = (int) worldToScreenZ(
                    minecraft.player.getZ()
            );

            if (insideMap(playerX, playerZ)) {
                GuiComponent.fill(
                        pose,
                        playerX - 3,
                        playerZ - 3,
                        playerX + 4,
                        playerZ + 4,
                        0xFFFFFFFF
                );

                drawDirectionArrow(
                        pose,
                        playerX,
                        playerZ,
                        minecraft.player.getYRot(),
                        9,
                        0xFF35E879
                );
            }
        }

        String scale = "Масштаб: "
                + String.format("%.1f", mapZoom);

        font.draw(
                pose,
                scale,
                mapX + 3,
                mapY + mapHeight - 10,
                0xFFFFFFFF
        );

        font.draw(
                pose,
                "Колесо: масштаб • Перетаскивание: обзор",
                mapX + 3,
                                mapY + 3,
                0xFFFFFFFF
        );
    }

    private static void drawMarker(
            PoseStack pose,
            double worldX,
            double worldZ,
            int color
    ) {
        int x = (int) worldX;
        int y = (int) worldZ;

        if (!insideMap(x, y)) {
            return;
        }

        GuiComponent.fill(
                pose,
                x - 5,
                y - 5,
                x + 6,
                y + 6,
                0xFF101010
        );

        GuiComponent.fill(
                pose,
                x - 3,
                y - 3,
                x + 4,
                y + 4,
                color
        );
    }

    private static void drawDirectionArrow(
            PoseStack pose,
            int centerX,
            int centerY,
            float yaw,
            int length,
            int color
    ) {
        double angle = Math.toRadians(yaw);

        double dx = -Math.sin(angle);
        double dz = Math.cos(angle);

        int tipX = centerX + (int) Math.round(dx * length);
        int tipY = centerY + (int) Math.round(dz * length);

        drawMapLine(
                pose,
                centerX,
                centerY,
                tipX,
                tipY,
                color,
                2
        );

        double backX = -dx * 5.0D;
        double backY = -dz * 5.0D;
        double sideX = -dz * 4.0D;
        double sideY = dx * 4.0D;

        drawMapLine(
                pose,
                tipX,
                tipY,
                tipX + (int) Math.round(backX + sideX),
                tipY + (int) Math.round(backY + sideY),
                color,
                2
        );

        drawMapLine(
                pose,
                tipX,
                tipY,
                tipX + (int) Math.round(backX - sideX),
                tipY + (int) Math.round(backY - sideY),
                color,
                2
        );
    }

    private static void drawMapLine(
            PoseStack pose,
            int x1,
            int y1,
            int x2,
            int y2,
            int color,
            int thickness
    ) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);

        if (dx > mapWidth * 3 || dy > mapHeight * 3) {
            return;
        }

        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int error = dx - dy;

        while (true) {
            if (insideMap(x1, y1)) {
                GuiComponent.fill(
                        pose,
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

            int doubled = 2 * error;

            if (doubled > -dy) {
                error -= dy;
                x1 += sx;
            }

            if (doubled < dx) {
                error += dx;
                y1 += sy;
            }
        }
    }

    private static void renderDriver(
            PoseStack pose,
            Font font,
            int x,
            int y,
            int w
    ) {
        line(
                pose, font, x, y,
                "Номер автомобиля:",
                0xFFFFFFFF
        );

        input(
                pose, font,
                x, y + 14,
                w - 49,
                plate,
                plateFocus
        );

        button(
                pose, font,
                x + w - 45, y + 14,
                45, 16,
                "OK",
                0xFF356E9B
        );

        KarwaOrderView active = driverOrder();

        if (active != null) {
            int cy = y + 39;

            line(pose, font, x, cy,
                    "Активный заказ #" + active.id,
                    0xFFFFFFFF);

            line(pose, font, x, cy + 16,
                    "Пассажир: " + active.passengerName,
                    0xFFDDDDDD);

            line(pose, font, x, cy + 32,
                    "Стоимость: " + active.fare + " ₽",
                    0xFF7DE0A0);

            line(pose, font, x, cy + 48,
                    "Статус: " + status(active.status),
                    0xFFFFD36A);

            line(pose, font, x, cy + 64,
                    "Посадка: "
                            + coordinate(active.pickupX)
                            + ", "
                            + coordinate(active.pickupZ),
                    0xFFCCCCCC);

            line(pose, font, x, cy + 80,
                    "Высадка: "
                            + coordinate(active.destinationX)
                            + ", "
                            + coordinate(active.destinationZ),
                    0xFFCCCCCC);

            String next = nextButton(active.status);

            if (next != null) {
                button(
                        pose, font,
                        x, cy + 101,
                        w, 18,
                        next,
                        0xFF287B55
                );
            }

            return;
        }

        line(
                pose, font, x, y + 39,
                "Доступные заказы:",
                0xFFFFFFFF
        );

        int cy = y + 56;
        int shown = 0;

        for (KarwaOrderView order : ClientKarwaData.getOrders()) {
            if (!"WAITING".equals(order.status)
                    || order.passengerName.equals(playerName())) {
                continue;
            }

            if (shown >= 2) {
                break;
            }

            shown++;

            line(
                    pose, font, x, cy,
                    "#" + order.id + " • " + order.passengerName,
                    0xFFFFFFFF
            );

            line(
                    pose, font, x, cy + 13,
                    Math.round(order.distance)
                            + " блоков • "
                            + order.fare + " ₽",
                    0xFF7DE0A0
            );

            line(
                    pose, font, x, cy + 26,
                    "От: "
                            + coordinate(order.pickupX)
                            + ", "
                            + coordinate(order.pickupZ),
                    0xFFBBBBBB
            );

            button(
                    pose, font,
                    x, cy + 39,
                    w / 2 - 2, 16,
                    "ПРИНЯТЬ",
                    0xFF287B55
            );

            button(
                    pose, font,
                    x + w / 2 + 2, cy + 39,
                    w / 2 - 2, 16,
                    "СКРЫТЬ",
                    0xFF555B65
            );

            cy += 65;
        }
                if (shown == 0) {
            line(
                    pose, font, x, cy,
                    "Пока нет доступных заказов",
                    0xFFBBBBBB
            );
        }
    }

    public static boolean click(
            double mouseX,
            double mouseY,
            int sx,
            int sy,
            int sw,
            boolean driver
    ) {
        int x = sx + 8;
        int w = sw - 16;
        int y = sy + 91;

        if (!driver) {
            KarwaOrderView order = passengerOrder();

            if (order != null) {
                if (cancellable(order.status)
                        && inside(
                        mouseX,
                        mouseY,
                        x,
                        y + 127,
                        w,
                        18
                )) {
                    QPayNetwork.sendKarwaAction(
                            KarwaActionPacket.cancelOrder(order.id)
                    );

                    notice = "Отмена отправлена";
                }

                return true;
            }

            int tabY = y + 17;
            int tabGap = 3;
            int tabWidth = (w - tabGap) / 2;

            if (inside(
                    mouseX,
                    mouseY,
                    x,
                    tabY,
                    tabWidth,
                    14
            )) {
                selectionMode = PICKUP_MODE;
                notice = "Выберите место посадки";
                return true;
            }

            if (inside(
                    mouseX,
                    mouseY,
                    x + tabWidth + tabGap,
                    tabY,
                    tabWidth,
                    14
            )) {
                selectionMode = DESTINATION_MODE;
                notice = "Выберите место высадки";
                return true;
            }

            if (insideMap(mouseX, mouseY)) {
                Minecraft minecraft = Minecraft.getInstance();

                if (minecraft.player == null
                        || minecraft.level == null
                        || minecraft.level.dimension() != Level.OVERWORLD) {
                    notice = "Доступно только в Верхнем мире";
                    return true;
                }

                mapDragging = true;
                mapWasDragged = false;
                lastMouseX = mouseX;
                lastMouseY = mouseY;

                return true;
            }

            if (inside(
                    mouseX,
                    mouseY,
                    x,
                    y + 155,
                    w,
                    18
            )) {
                QMapsRoutePlanner.Route route = getPreviewRoute();

                if (!pickupSelected || !destinationSelected) {
                    notice = "Сначала выберите обе точки";
                    return true;
                }

                if (route == null) {
                    notice = "Маршрут не найден";
                    return true;
                }

                QPayNetwork.sendKarwaAction(
                        KarwaActionPacket.createOrderAt(
                                pickupX,
                                pickupZ,
                                destinationX,
                                destinationZ
                        )
                );

                notice = "Заказ отправлен";
                return true;
            }

            return true;
        }

        plateFocus = inside(
                mouseX,
                mouseY,
                x,
                y + 14,
                w - 49,
                18
        );

        if (inside(
                mouseX,
                mouseY,
                x + w - 45,
                y + 14,
                45,
                16
        )) {
            if (plate.trim().length() < 2) {
                notice = "Номер слишком короткий";
            } else {
                QPayNetwork.sendKarwaAction(
                        KarwaActionPacket.setPlate(plate.trim())
                );

                notice = "Номер отправлен";
            }

            plateFocus = false;
            return true;
        }

        KarwaOrderView active = driverOrder();

        if (active != null) {
            int cy = y + 39;

            if (inside(
                    mouseX,
                    mouseY,
                    x,
                    cy + 101,
                    w,
                    18
            )) {
                String next = nextValue(active.status);

                if (next != null) {
                    QPayNetwork.sendKarwaAction(
                            KarwaActionPacket.updateStatus(
                                    active.id,
                                    OrderStatus.valueOf(next)
                            )
                    );

                    notice = "Статус обновлён";
                }

                return true;
            }

            return true;
        }

        int cy = y + 56;
        int shown = 0;

        for (KarwaOrderView order : ClientKarwaData.getOrders()) {
            if (!"WAITING".equals(order.status)
                    || order.passengerName.equals(playerName())) {
                continue;
            }

            if (shown >= 2) {
                break;
            }

            shown++;

            if (inside(
                    mouseX,
                    mouseY,
                    x,
                    cy + 39,
                    w / 2 - 2,
                    16
            )) {
                QPayNetwork.sendKarwaAction(
                        KarwaActionPacket.acceptOrder(order.id)
                );

                notice = "Принятие отправлено";
                return true;
            }

            if (inside(
                    mouseX,
                    mouseY,
                    x + w / 2 + 2,
                    cy + 39,
                    w / 2 - 2,
                    16
            )) {
                QPayNetwork.sendKarwaAction(
                        KarwaActionPacket.declineOrder(order.id)
                );

                notice = "Заказ скрыт";
                return true;
            }

            cy += 65;
        }

        return true;
    }

    public static boolean charTyped(char character) {
        if (plateFocus
                && (Character.isLetterOrDigit(character)
                || character == '-'
                || character == ' ')) {

            if (plate.length() < 12) {
                plate += Character.toUpperCase(character);
            }

            return true;
        }

        return false;
    }

    public static boolean keyPressed(int key) {
        if (key == 256) {
            plateFocus = false;
            return false;
        }

        if (key == 259 && plateFocus && !plate.isEmpty()) {
            plate = plate.substring(0, plate.length() - 1);
            return true;
        }

        if ((key == 257 || key == 335) && plateFocus) {
            if (plate.trim().length() >= 2) {
                QPayNetwork.sendKarwaAction(
                        KarwaActionPacket.setPlate(plate.trim())
                );

                notice = "Номер отправлен";
            }
                        plateFocus = false;
            return true;
        }

        return plateFocus;
    }

    private static KarwaOrderView passengerOrder() {
        String name = playerName();

        for (KarwaOrderView order : ClientKarwaData.getOrders()) {
            if (name.equals(order.passengerName)
                    && active(order.status)) {
                return order;
            }
        }

        return null;
    }

    private static KarwaOrderView driverOrder() {
        String name = playerName();

        for (KarwaOrderView order : ClientKarwaData.getOrders()) {
            if (name.equals(order.driverName)
                    && active(order.status)) {
                return order;
            }
        }

        return null;
    }

    private static String playerName() {
        Minecraft minecraft = Minecraft.getInstance();

        return minecraft.player == null
                ? ""
                : minecraft.player.getGameProfile().getName();
    }

    private static boolean active(String status) {
        return "WAITING".equals(status)
                || "ACCEPTED".equals(status)
                || "PICKUP".equals(status)
                || "IN_RIDE".equals(status);
    }

    private static boolean cancellable(String status) {
        return "WAITING".equals(status)
                || "ACCEPTED".equals(status)
                || "PICKUP".equals(status);
    }

    private static String nextButton(String status) {
        if ("ACCEPTED".equals(status)) {
            return "ОТМЕТИТЬ ПРИБЫТИЕ";
        }

        if ("PICKUP".equals(status)) {
            return "НАЧАТЬ ПОЕЗДКУ";
        }

        if ("IN_RIDE".equals(status)) {
            return "ЗАВЕРШИТЬ ПОЕЗДКУ";
        }

        return null;
    }

    private static String nextValue(String status) {
        if ("ACCEPTED".equals(status)) {
            return "PICKUP";
        }

        if ("PICKUP".equals(status)) {
            return "IN_RIDE";
        }

        if ("IN_RIDE".equals(status)) {
            return "COMPLETED";
        }

        return null;
    }

    private static String status(String value) {
        if ("WAITING".equals(value)) {
            return "Ищем водителя";
        }

        if ("ACCEPTED".equals(value)) {
            return "Водитель едет к вам";
        }

        if ("PICKUP".equals(value)) {
            return "Водитель прибыл";
        }

        if ("IN_RIDE".equals(value)) {
            return "В поездке";
        }

        if ("COMPLETED".equals(value)) {
            return "Завершена";
        }

        if ("CANCELLED".equals(value)) {
            return "Отменена";
        }

        return value;
    }

    private static void input(
            PoseStack pose,
            Font font,
            int x,
            int y,
            int w,
            String value,
            boolean focus
    ) {
        GuiComponent.fill(
                pose,
                x, y,
                x + w, y + 18,
                focus ? 0xFF414B58 : 0xFF292D34
        );

        GuiComponent.fill(
                pose,
                x, y,
                x + w, y + 1,
                focus ? 0xFF75B8EF : 0xFF555B65
        );

        String text = value.isEmpty()
                ? (focus ? "|" : "Нажмите для ввода")
                : value;

        font.draw(
                pose,
                fit(font, text, w - 8),
                x + 4,
                y + 5,
                value.isEmpty() ? 0xFF999999 : 0xFFFFFFFF
        );
    }

    private static void button(
            PoseStack pose,
            Font font,
            int x,
            int y,
            int w,
            int h,
            String text,
            int color
    ) {
        GuiComponent.fill(
                pose,
                x, y,
                x + w, y + h,
                color
        );

        String fitted = fit(font, text, w - 6);

        font.draw(
                pose,
                fitted,
                x + Math.max(3, (w - font.width(fitted)) / 2),
                y + (h - 8) / 2,
                0xFFFFFFFF
        );
    }

    private static void line(
            PoseStack pose,
            Font font,
            int x,
            int y,
            String text,
            int color
    ) {
        font.draw(
                pose,
                fit(font, text, 164),
                x,
                y,
                color
        );
    }

    private static void drawCentered(
            PoseStack pose,
            Font font,
            String text,
            int centerX,
            int y,
            int color
    ) {
        font.draw(
                pose,
                text,
                centerX - font.width(text) / 2,
                y,
                color
        );
    }

    private static String fit(
            Font font,
            String text,
            int maxWidth
    ) {
        if (font.width(text) <= maxWidth) {
            return text;
        }

        while (!text.isEmpty()
                && font.width(text + "...") > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }

        return text + "...";
    }

    private static String dash(String value) {
        return value == null || value.isBlank()
                ? "—"
                : value;
    }

    private static String coordinate(double value) {
        return String.valueOf(Math.round(value));
    }

    private static String pointText(
            boolean selected,
            double x,
            double z
    ) {
        return selected
                ? coordinate(x) + ", " + coordinate(z)
                : "не выбрана";
    }

    private static boolean inside(
            double mouseX,
            double mouseY,
            int x,
            int y,
            int w,
            int h
    ) {
        return mouseX >= x
                && mouseX <= x + w
                && mouseY >= y
                && mouseY <= y + h;
    }
}