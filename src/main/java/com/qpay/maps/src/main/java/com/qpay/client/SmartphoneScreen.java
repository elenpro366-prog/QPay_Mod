package com.qpay.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.qpay.network.QPayNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.Level;

import java.util.List;

public class SmartphoneScreen extends Screen {

    private final boolean creative;

    private String notification = "";
    private String openedApp = null;

    private int phoneX, phoneY;
    private int phoneW, phoneH;

    private int screenX, screenY;
    private int screenW, screenH;

    private int powerX, powerY;

    private int tileWidth;
    private int gridX, gridY;

    private static final int MAP_TEXTURE_SIZE = 128;

    private NativeImage mapImage;
    private DynamicTexture mapTexture;
    private ResourceLocation mapTextureLocation;

    private double mapCenterX;
    private double mapCenterZ;
    private double mapZoom = 3.0;

    private boolean mapInitialized;
    private boolean mapDragging;
    private boolean mapWasDragged;

    private double lastMouseX;
    private double lastMouseY;

    private int mapUpdateTimer;

    private int mapLeft;
    private int mapTop;
    private int mapWidth;
    private int mapHeight;

    private boolean routeMode;
    private Double routeStartX;
    private Double routeStartZ;
    private Double routeEndX;
    private Double routeEndZ;

    private QMapsRoutePlanner.Route currentRoute;
    private String routeStatus = "";

    private static final int ROUTE_BUTTON_WIDTH = 58;
    private static final int CLEAR_BUTTON_WIDTH = 48;
    private static final int MAP_BUTTON_HEIGHT = 14;

    private static final String[] NORMAL_APPS = {
            "Карты", "Karwa", "Вод.", "QPay", "Маг."
    };

    private static final String[] CREATIVE_APPS = {
            "Карты", "Karwa", "Вод.", "QPay", "Маг.", "Ред.", "QPay+"
    };

    private static final int[] ICON_COLORS = {
            0xFF399DCE,
            0xFF37A86C,
            0xFF5795D0,
            0xFFD58A25,
            0xFF888888,
            0xFF9B50BD,
            0xFFCC4D9C
    };

    public SmartphoneScreen(boolean creative) {
        super(Component.literal("QPhone"));
        this.creative = creative;
    }

    private String[] getApps() {
        return creative ? CREATIVE_APPS : NORMAL_APPS;
    }

    private void updateLayout() {
        phoneH = Math.min(320, height - 16);
        phoneW = (int) (phoneH * 0.60);

        if (phoneW > width - 16) {
            phoneW = width - 16;
            phoneH = (int) (phoneW / 0.60);
        }

        phoneX = (width - phoneW) / 2;
        phoneY = (height - phoneH) / 2;

        screenX = phoneX + 8;
        screenY = phoneY + 22;

        screenW = phoneW - 16;
        screenH = phoneH - 44;

        powerX = screenX + screenW - 19;
        powerY = screenY + 5;

        tileWidth = (screenW - 18) / 3;

        gridX = screenX + 6;
        gridY = screenY + 49;

        mapLeft = screenX + 5;
        mapTop = screenY + 83;
        mapWidth = screenW - 10;
        mapHeight = screenH - 92;
    }

    private String getMinecraftTime() {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null) {
            return "--:--";
        }

        long dayTime = minecraft.level.getDayTime() % 24000L;
        long adjustedTime = (dayTime + 6000L) % 24000L;

        int hours = (int) (adjustedTime / 1000L);
        int minutes = (int) ((adjustedTime % 1000L) * 60L / 1000L);

        return String.format("%02d:%02d", hours, minutes);
    }

    private void createMapTexture() {
        releaseMapTexture();

        mapImage = new NativeImage(
                MAP_TEXTURE_SIZE,
                MAP_TEXTURE_SIZE,
                false
        );

        mapTexture = new DynamicTexture(mapImage);

        mapTextureLocation =
                Minecraft.getInstance()
                        .getTextureManager()
                        .register("qpay_phone_map", mapTexture);
    }

    private void releaseMapTexture() {
        if (mapTextureLocation != null) {
            Minecraft.getInstance()
                    .getTextureManager()
                    .release(mapTextureLocation);
        }

        mapTextureLocation = null;
        mapTexture = null;
        mapImage = null;
    }

    private void initializeMap() {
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
        updatePhoneMapTexture();
    }

    private void updatePhoneMapTexture() {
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
                                + (x + 0.5 - MAP_TEXTURE_SIZE / 2.0) * mapZoom
                );

                int worldZ = (int) Math.floor(
                        mapCenterZ
                                + (z + 0.5 - MAP_TEXTURE_SIZE / 2.0) * mapZoom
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
                        .getMapColor(level, surface).col;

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

    private void setMapPixel(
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

    private double mapWorldToScreenX(double worldX) {
        return mapLeft + mapWidth / 2.0
                + (worldX - mapCenterX) / mapZoom
                * mapWidth / MAP_TEXTURE_SIZE;
    }

    private double mapWorldToScreenZ(double worldZ) {
        return mapTop + mapHeight / 2.0
                + (worldZ - mapCenterZ) / mapZoom
                * mapHeight / MAP_TEXTURE_SIZE;
    }

    private double mapScreenToWorldX(double screenX) {
        return mapCenterX
                + (screenX - (mapLeft + mapWidth / 2.0))
                * mapZoom * MAP_TEXTURE_SIZE / Math.max(1, mapWidth);
    }

    private double mapScreenToWorldZ(double screenY) {
        return mapCenterZ
                + (screenY - (mapTop + mapHeight / 2.0))
                * mapZoom * MAP_TEXTURE_SIZE / Math.max(1, mapHeight);
    }

    private boolean isInsideMap(double mouseX, double mouseY) {
        return mouseX >= mapLeft
                && mouseX <= mapLeft + mapWidth
                && mouseY >= mapTop
                && mouseY <= mapTop + mapHeight;
    }

    private int getRouteButtonX() {
        return mapLeft + 4;
    }

    private int getClearButtonX() {
        return getRouteButtonX() + ROUTE_BUTTON_WIDTH + 4;
    }

    private int getMapButtonY() {
        return mapTop + 4;
    }

    private boolean isInsideRouteButton(double mouseX, double mouseY) {
        return mouseX >= getRouteButtonX()
                && mouseX <= getRouteButtonX() + ROUTE_BUTTON_WIDTH
                && mouseY >= getMapButtonY()
                && mouseY <= getMapButtonY() + MAP_BUTTON_HEIGHT;
    }

    private boolean isInsideClearButton(double mouseX, double mouseY) {
        return mouseX >= getClearButtonX()
                && mouseX <= getClearButtonX() + CLEAR_BUTTON_WIDTH
                && mouseY >= getMapButtonY()
                && mouseY <= getMapButtonY() + MAP_BUTTON_HEIGHT;
    }

    private void clearRoute() {
        routeMode = false;

        routeStartX = null;
        routeStartZ = null;
        routeEndX = null;
        routeEndZ = null;

        currentRoute = null;
        routeStatus = "Маршрут сброшен";
    }

    private void beginRouteMode() {
        routeMode = !routeMode;

        if (routeMode) {
            routeStartX = null;
            routeStartZ = null;
            routeEndX = null;
            routeEndZ = null;
            currentRoute = null;

            routeStatus = "Выберите точку отправления";
        } else {
            routeStatus = "Режим маршрута выключен";
        }
    }

    private void selectRoutePoint(double mouseX, double mouseY) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            routeStatus = "Маршруты доступны только в Верхнем мире";
            return;
        }

        double worldX = mapScreenToWorldX(mouseX);
        double worldZ = mapScreenToWorldZ(mouseY);

        if (routeStartX == null) {
            routeStartX = worldX;
            routeStartZ = worldZ;

            routeEndX = null;
            routeEndZ = null;
            currentRoute = null;

            routeStatus = "Теперь выберите пункт назначения";
            return;
        }

        routeEndX = worldX;
        routeEndZ = worldZ;

        currentRoute = QMapsRoutePlanner.findRoute(
                ClientQMapsData.getRoads(),
                ClientQMapsData.getIntersections(),
                routeStartX,
                routeStartZ,
                routeEndX,
                routeEndZ
        );

        routeMode = false;

        if (currentRoute == null) {
            routeStatus = "Маршрут не найден. Проверьте дороги";
        } else {
            routeStatus = "Маршрут: "
                    + Math.round(currentRoute.getDistance())
                    + " блоков";
        }
    }

    private void drawMapLine(
            PoseStack poseStack,
            int x1,
            int y1,
            int x2,
            int y2,
            int color
    ) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);

        if (dx > mapWidth * 2 || dy > mapHeight * 2) {
            return;
        }

        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int error = dx - dy;

        while (true) {
            if (x1 >= mapLeft && x1 < mapLeft + mapWidth
                    && y1 >= mapTop && y1 < mapTop + mapHeight) {
                fill(
                        poseStack,
                        x1 - 1,
                        y1 - 1,
                        x1 + 2,
                        y1 + 2,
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

    private void drawRouteLine(
            PoseStack poseStack,
            int x1,
            int y1,
            int x2,
            int y2
    ) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);

        if (dx > mapWidth * 2 || dy > mapHeight * 2) {
            return;
        }

        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int error = dx - dy;

        while (true) {
            if (x1 >= mapLeft && x1 < mapLeft + mapWidth
                    && y1 >= mapTop && y1 < mapTop + mapHeight) {
                fill(
                        poseStack,
                        x1 - 2,
                        y1 - 2,
                        x1 + 3,
                        y1 + 3,
                        0xFF101010
                );

                fill(
                        poseStack,
                        x1 - 1,
                        y1 - 1,
                        x1 + 2,
                        y1 + 2,
                        0xFF31E9F4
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

    private void drawRoute(PoseStack poseStack) {
        if (currentRoute == null) {
            return;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                currentRoute.getPoints();

        for (int i = 1; i < points.size(); i++) {
            QMapsRoutePlanner.RoutePoint first = points.get(i - 1);
            QMapsRoutePlanner.RoutePoint second = points.get(i);

            drawRouteLine(
                    poseStack,
                    (int) mapWorldToScreenX(first.getX()),
                    (int) mapWorldToScreenZ(first.getZ()),
                    (int) mapWorldToScreenX(second.getX()),
                    (int) mapWorldToScreenZ(second.getZ())
            );
        }

        if (routeStartX != null && routeStartZ != null) {
            int x = (int) mapWorldToScreenX(routeStartX);
            int y = (int) mapWorldToScreenZ(routeStartZ);

            fill(
                    poseStack,
                    x - 4,
                    y - 4,
                    x + 5,
                    y + 5,
                    0xFF38E66B
            );
        }

        if (routeEndX != null && routeEndZ != null) {
            int x = (int) mapWorldToScreenX(routeEndX);
            int y = (int) mapWorldToScreenZ(routeEndZ);

            fill(
                    poseStack,
                    x - 4,
                    y - 4,
                    x + 5,
                    y + 5,
                    0xFFFF5A5A
            );
        }
    }

    private void drawMapControls(
            PoseStack poseStack,
            int mouseX,
            int mouseY
    ) {
        int buttonY = getMapButtonY();

        boolean routeHovered =
                mouseX >= getRouteButtonX()
                        && mouseX <= getRouteButtonX() + ROUTE_BUTTON_WIDTH
                        && mouseY >= buttonY
                        && mouseY <= buttonY + MAP_BUTTON_HEIGHT;

        boolean clearHovered =
                mouseX >= getClearButtonX()
                        && mouseX <= getClearButtonX() + CLEAR_BUTTON_WIDTH
                        && mouseY >= buttonY
                        && mouseY <= buttonY + MAP_BUTTON_HEIGHT;

        fill(
                poseStack,
                getRouteButtonX(),
                buttonY,
                getRouteButtonX() + ROUTE_BUTTON_WIDTH,
                buttonY + MAP_BUTTON_HEIGHT,
                routeMode ? 0xFF287B55
                        : routeHovered ? 0xFF626A75 : 0xFF30343B
        );

        drawCenteredString(
                poseStack,
                font,
                routeMode ? "Выбор..." : "Маршрут",
                getRouteButtonX() + ROUTE_BUTTON_WIDTH / 2,
                buttonY + 3,
                0xFFFFFFFF
        );

        fill(
                poseStack,
                getClearButtonX(),
                buttonY,
                getClearButtonX() + CLEAR_BUTTON_WIDTH,
                buttonY + MAP_BUTTON_HEIGHT,
                clearHovered ? 0xFF626A75 : 0xFF30343B
        );

        drawCenteredString(
                poseStack,
                font,
                "Сброс",
                getClearButtonX() + CLEAR_BUTTON_WIDTH / 2,
                buttonY + 3,
                0xFFFFFFFF
        );
    }

    private void renderPhoneMap(
            PoseStack poseStack,
            int mouseX,
            int mouseY
    ) {
        fill(
                poseStack,
                mapLeft - 1,
                mapTop - 1,
                mapLeft + mapWidth + 1,
                mapTop + mapHeight + 1,
                0xFF080808
        );

        if (mapTextureLocation != null) {
            RenderSystem.setShaderTexture(0, mapTextureLocation);

            blit(
                    poseStack,
                    mapLeft,
                    mapTop,
                    mapWidth,
                    mapHeight,
                    0,
                    0,
                    MAP_TEXTURE_SIZE,
                    MAP_TEXTURE_SIZE,
                    MAP_TEXTURE_SIZE,
                    MAP_TEXTURE_SIZE
            );
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            drawCenteredString(
                    poseStack,
                    font,
                    "Доступно только в Верхнем мире",
                    mapLeft + mapWidth / 2,
                    mapTop + mapHeight / 2,
                    0xFFFFFFFF
            );
            return;
        }

        for (ClientQMapsData.RoadView road :
                ClientQMapsData.getRoads()) {

            List<BlockPos> points = road.getPoints();

            for (int i = 1; i < points.size(); i++) {
                BlockPos first = points.get(i - 1);
                BlockPos second = points.get(i);

                drawMapLine(
                        poseStack,
                        (int) mapWorldToScreenX(first.getX() + 0.5),
                        (int) mapWorldToScreenZ(first.getZ() + 0.5),
                        (int) mapWorldToScreenX(second.getX() + 0.5),
                        (int) mapWorldToScreenZ(second.getZ() + 0.5),
                        0xFFFFD34D
                );
            }
        }

        drawRoute(poseStack);

        for (BlockPos point : ClientQMapsData.getIntersections()) {
            int x = (int) mapWorldToScreenX(point.getX() + 0.5);
            int y = (int) mapWorldToScreenZ(point.getZ() + 0.5);

            if (x >= mapLeft && x <= mapLeft + mapWidth
                    && y >= mapTop && y <= mapTop + mapHeight) {
                fill(
                        poseStack,
                        x - 3,
                        y - 3,
                        x + 4,
                        y + 4,
                        0xFFFFF3A0
                );
            }
        }

        if (minecraft.player != null) {
            int playerX = (int) mapWorldToScreenX(
                    minecraft.player.getX()
            );

            int playerY = (int) mapWorldToScreenZ(
                    minecraft.player.getZ()
            );

            if (playerX >= mapLeft && playerX <= mapLeft + mapWidth
                    && playerY >= mapTop && playerY <= mapTop + mapHeight) {

                fill(
                        poseStack,
                        playerX - 4,
                        playerY - 4,
                        playerX + 5,
                        playerY + 5,
                        0xFFFFFFFF
                );

                fill(
                        poseStack,
                        playerX - 2,
                        playerY - 2,
                        playerX + 3,
                        playerY + 3,
                        0xFF30EE65
                );
            }
        }

        drawString(
                poseStack,
                font,
                "Дорог: " + ClientQMapsData.getRoads().size(),
                mapLeft + 3,
                mapTop + 22,
                0xFFFFFFFF
        );

        if (!routeStatus.isEmpty()) {
            drawString(
                    poseStack,
                    font,
                    routeStatus,
                    mapLeft + 3,
                    mapTop + mapHeight - 10,
                    0xFFFFFFFF
            );
        } else {
            drawString(
                    poseStack,
                    font,
                    "Масштаб: " + String.format("%.1f", mapZoom),
                    mapLeft + 3,
                    mapTop + mapHeight - 10,
                    0xFFFFFFFF
            );
        }

        drawMapControls(poseStack, mouseX, mouseY);
    }

    @Override
    public void tick() {
        super.tick();

        if ("Карты".equals(openedApp)) {
            mapUpdateTimer++;

            if (mapUpdateTimer >= 20) {
                mapUpdateTimer = 0;
                updatePhoneMapTexture();
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(
            PoseStack poseStack,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        updateLayout();

        fill(poseStack, 0, 0, width, height, 0x55000000);

        fill(
                poseStack,
                phoneX + 4,
                phoneY + 5,
                phoneX + phoneW + 4,
                phoneY + phoneH + 5,
                0x77000000
        );

        fill(
                poseStack,
                phoneX,
                phoneY,
                phoneX + phoneW,
                phoneY + phoneH,
                0xFF202124
        );

        fill(
                poseStack,
                phoneX + 3,
                phoneY + 3,
                phoneX + phoneW - 3,
                phoneY + phoneH - 3,
                0xFF55575B
        );

        fill(
                poseStack,
                phoneX + 6,
                phoneY + 6,
                phoneX + phoneW - 6,
                phoneY + phoneH - 6,
                0xFF171719
        );

        int screenColor = creative ? 0xFF650B67 : 0xFF28101F;

        fill(
                poseStack,
                screenX,
                screenY,
                screenX + screenW,
                screenY + screenH,
                screenColor
        );

        int accent = creative ? 0xFFBA27B9 : 0xFFD16B23;

        fill(
                poseStack,
                screenX,
                screenY + 19,
                screenX + screenW,
                screenY + 45,
                accent
        );

        fill(
                poseStack,
                phoneX + phoneW / 2 - 13,
                phoneY + 10,
                phoneX + phoneW / 2 + 9,
                phoneY + 13,
                0xFF080808
        );

        fill(
                poseStack,
                phoneX + phoneW / 2 + 17,
                phoneY + 9,
                phoneX + phoneW / 2 + 22,
                phoneY + 14,
                0xFF293F65
        );

        drawCenteredString(
                poseStack,
                font,
                getMinecraftTime(),
                screenX + screenW / 2,
                screenY + 5,
                0xFFFFFFFF
        );

        drawString(
                poseStack,
                font,
                "QPhone",
                screenX + 5,
                screenY + 27,
                0xFFFFFFFF
        );

        if (creative) {
            drawString(
                    poseStack,
                    font,
                    "CREATIVE",
                    screenX + 5,
                    screenY + 36,
                    0xFFFFB8FF
            );
        }

        powerX = screenX + screenW - 19;
        powerY = screenY + 5;

        fill(
                poseStack,
                powerX,
                powerY,
                powerX + 13,
                powerY + 13,
                0xFFB63D3D
        );

        drawCenteredString(
                poseStack,
                font,
                "X",
                powerX + 6,
                powerY + 3,
                0xFFFFFFFF
        );

        if (openedApp == null) {
            renderHomeScreen(poseStack, mouseX, mouseY);
        } else {
            renderOpenedApp(poseStack, mouseX, mouseY);
        }

        if (!notification.isEmpty()) {
            fill(
                    poseStack,
                    screenX + 3,
                    screenY + screenH - 20,
                    screenX + screenW - 3,
                    screenY + screenH - 4,
                    0xEE202020
            );

            drawCenteredString(
                    poseStack,
                    font,
                    notification,
                    screenX + screenW / 2,
                    screenY + screenH - 15,
                    0xFFFFFFFF
            );
        }

        fill(
                poseStack,
                phoneX + phoneW / 2 - 15,
                phoneY + phoneH - 16,
                phoneX + phoneW / 2 + 15,
                phoneY + phoneH - 10,
                0xFF080808
        );

        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    private void renderHomeScreen(
            PoseStack poseStack,
            int mouseX,
            int mouseY
    ) {
        String[] apps = getApps();

        for (int i = 0; i < apps.length; i++) {
            int column = i % 3;
            int row = i / 3;

            int x = gridX + column * (tileWidth + 3);
            int y = gridY + row * 39;

            int iconSize = Math.min(24, tileWidth - 3);

            int iconX = x + (tileWidth - iconSize) / 2;
            int iconY = y;

            fill(
                    poseStack,
                    iconX - 2,
                    iconY - 2,
                    iconX + iconSize + 2,
                    iconY + iconSize + 2,
                    0xFF111111
            );

            fill(
                    poseStack,
                    iconX,
                    iconY,
                    iconX + iconSize,
                    iconY + iconSize,
                    ICON_COLORS[i]
            );

            drawCenteredString(
                    poseStack,
                    font,
                    apps[i].substring(0, 1),
                    iconX + iconSize / 2,
                    iconY + 7,
                    0xFFFFFFFF
            );

            drawCenteredString(
                    poseStack,
                    font,
                    apps[i],
                    x + tileWidth / 2,
                    y + iconSize + 3,
                    0xFFFFFFFF
            );

            if (mouseX >= x && mouseX <= x + tileWidth
                    && mouseY >= y && mouseY <= y + 36) {
                fill(
                        poseStack,
                        x,
                        y,
                        x + tileWidth,
                        y + 36,
                        0x22FFFFFF
                );
            }
        }
    }

    private void renderOpenedApp(
            PoseStack poseStack,
            int mouseX,
            int mouseY
    ) {
        drawString(
                poseStack,
                font,
                "< НАЗАД",
                screenX + 6,
                screenY + 51,
                0xFFFFFFFF
        );

        drawCenteredString(
                poseStack,
                font,
                openedApp,
                screenX + screenW / 2,
                screenY + 72,
                0xFFFFFFFF
        );

        if (openedApp.equals("Карты")) {
            renderPhoneMap(poseStack, mouseX, mouseY);

        } else if (openedApp.equals("QPay")) {
            int cardColor = creative ? 0xFF9A168F : 0xFFB85A19;

            fill(
                    poseStack,
                    screenX + 8,
                    screenY + 91,
                    screenX + screenW - 8,
                    screenY + 143,
                    cardColor
            );

            drawString(
                    poseStack,
                    font,
                    "BALANCE",
                    screenX + 15,
                    screenY + 98,
                    0xFFFFFFFF
            );

            drawString(
                    poseStack,
                    font,
                    ClientBankData.getBalance() + " ₽",
                    screenX + 15,
                    screenY + 117,
                    0xFFFFFFFF
            );

            drawString(
                    poseStack,
                    font,
                    "ACCOUNT NUMBER",
                    screenX + 8,
                    screenY + 150,
                    0xFFFFFFFF
            );

            drawString(
                    poseStack,
                    font,
                    ClientBankData.getAccountNumber(),
                    screenX + 8,
                    screenY + 162,
                    0xFFCCCCCC
            );

            drawString(
                    poseStack,
                    font,
                    "CARD: " + ClientBankData.getCardType(),
                    screenX + 8,
                    screenY + 180,
                    0xFFCCCCCC
            );

            drawString(
                    poseStack,
                    font,
                    "TRANSACTIONS",
                    screenX + 8,
                    screenY + 201,
                    0xFFFFFFFF
            );

            List<String> transactions =
                    ClientBankData.getTransactions();

            if (transactions.isEmpty()) {
                drawString(
                        poseStack,
                        font,
                        "Нет транзакций",
                        screenX + 8,
                        screenY + 216,
                        0xFFCCCCCC
                );
            } else {
                int y = screenY + 215;

                for (int i = 0; i < Math.min(3, transactions.size()); i++) {
                    drawString(
                            poseStack,
                            font,
                            transactions.get(i),
                            screenX + 8,
                            y,
                            0xFFCCCCCC
                    );

                    y += 13;
                }
            }

        } else {
            drawCenteredString(
                    poseStack,
                    font,
                    "Приложение готовится",
                    screenX + screenW / 2,
                    screenY + 120,
                    0xFFFFFFFF
            );
        }
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        updateLayout();

        if (button == 0) {
            if (mouseX >= powerX && mouseX <= powerX + 13
                    && mouseY >= powerY && mouseY <= powerY + 13) {
                Minecraft.getInstance().setScreen(null);
                return true;
            }

            if (openedApp != null) {
                if (mouseX >= screenX + 4
                        && mouseX <= screenX + 65
                        && mouseY >= screenY + 47
                        && mouseY <= screenY + 68) {
                    openedApp = null;
                    notification = "";
                    routeMode = false;
                    releaseMapTexture();
                    return true;
                }

                if ("Карты".equals(openedApp)
                        && isInsideMap(mouseX, mouseY)) {

                    if (isInsideRouteButton(mouseX, mouseY)) {
                        beginRouteMode();
                        return true;
                    }

                    if (isInsideClearButton(mouseX, mouseY)) {
                        clearRoute();
                        return true;
                    }

                    mapDragging = true;
                    mapWasDragged = false;
                    lastMouseX = mouseX;
                    lastMouseY = mouseY;

                    return true;
                }

                return true;
            }

            String[] apps = getApps();

            for (int i = 0; i < apps.length; i++) {
                int column = i % 3;
                int row = i / 3;

                int x = gridX + column * (tileWidth + 3);
                int y = gridY + row * 39;

                if (mouseX >= x && mouseX <= x + tileWidth
                        && mouseY >= y && mouseY <= y + 36) {

                    if ("QPay+".equals(apps[i])) {
                        Minecraft.getInstance().setScreen(
                                new QPayCreativeScreen()
                        );
                        return true;
                    }

                    if ("Ред.".equals(apps[i]) && creative) {
                        Minecraft.getInstance().setScreen(
                                new MapEditorScreen()
                        );
                        return true;
                    }

                    openedApp = apps[i];
                    notification = "";

                    if ("Карты".equals(openedApp)) {
                        initializeMap();
                    }

                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(
            double mouseX,
            double mouseY,
            int button,
            double dragX,
            double dragY
    ) {
        if (button == 0 && mapDragging
                && "Карты".equals(openedApp)) {

            if (Math.abs(dragX) > 0.01 || Math.abs(dragY) > 0.01) {
                mapWasDragged = true;
            }

            mapCenterX -= dragX * mapZoom
                    * MAP_TEXTURE_SIZE / Math.max(1, mapWidth);

            mapCenterZ -= dragY * mapZoom
                    * MAP_TEXTURE_SIZE / Math.max(1, mapHeight);

            lastMouseX = mouseX;
            lastMouseY = mouseY;

            mapUpdateTimer = 20;
            return true;
        }

        return super.mouseDragged(
                mouseX,
                mouseY,
                button,
                dragX,
                dragY
        );
    }

    @Override
    public boolean mouseReleased(
            double mouseX,
            double mouseY,
            int button
    ) {
        if (button == 0 && mapDragging) {
            if (!mapWasDragged
                    && routeMode
                    && isInsideMap(mouseX, mouseY)) {
                selectRoutePoint(mouseX, mouseY);
            }

            mapDragging = false;
            mapWasDragged = false;

            return true;
        }

        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double delta
    ) {
        if ("Карты".equals(openedApp)
                && isInsideMap(mouseX, mouseY)) {

            mapZoom *= delta > 0 ? 0.8 : 1.25;
            mapZoom = Math.max(0.5, Math.min(32.0, mapZoom));

            mapUpdateTimer = 20;
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(
            int keyCode,
            int scanCode,
            int modifiers
    ) {
        if (keyCode == 256) {
            Minecraft.getInstance().setScreen(null);
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        releaseMapTexture();
        super.removed();
    }
}