package com.qpay.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.qpay.network.QMapsActionPacket;
import com.qpay.network.QPayNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

public class MapEditorScreen extends Screen {

    private static final int TEXTURE_SIZE = 256;

    private final List<BlockPos> roadPoints = new ArrayList<>();

    private double centerX;
    private double centerZ;

    private double blocksPerTexturePixel = 2.0;

    private boolean centerInitialized;

    private int mapX;
    private int mapY;
    private int mapWidth;
    private int mapHeight;

    private int panelX;
    private int panelWidth;
    private int panelTop;

    private EditBox roadNameField;

    private boolean oneWay;
    private boolean pendingIntersection;

    private boolean selectingRoad;
    private long selectedRoadId = -1L;
    private BlockPos selectedIntersection;

    private boolean leftMouseDown;
    private boolean dragging;

    private double mouseStartX;
    private double mouseStartY;

    private String status =
            "ЛКМ — точка | ПКМ — удалить | Колесо — масштаб";

    private NativeImage mapImage;
    private DynamicTexture mapTexture;
    private ResourceLocation mapTextureLocation;

    private int textureUpdateTimer;

    public MapEditorScreen() {
        super(Component.literal("QMaps Editor"));
    }

    @Override
    protected void init() {
        calculateLayout();

        Minecraft minecraft = Minecraft.getInstance();

        if (!centerInitialized && minecraft.player != null) {
            centerX = minecraft.player.getX();
            centerZ = minecraft.player.getZ();
            centerInitialized = true;
        }

        roadNameField = new EditBox(
                font,
                panelX + 8,
                panelTop + 31,
                panelWidth - 16,
                20,
                Component.literal("Название дороги")
        );

        roadNameField.setMaxLength(32);
        roadNameField.setSuggestion("Название дороги");

        addRenderableWidget(roadNameField);

        createMapTexture();
        updateMapTexture();
    }

    private void calculateLayout() {
        panelTop = 31;

        mapX = 8;
        mapY = 31;

        panelWidth = Math.min(
                200,
                Math.max(175, width / 3)
        );

        mapWidth = Math.max(
                100,
                width - panelWidth - 24
        );

        mapHeight = Math.max(
                100,
                height - 42
        );

        panelX = mapX + mapWidth + 8;
    }

    private int getButtonY(int index) {
        return panelTop + 96 + index * 27;
    }

    private void createMapTexture() {
        releaseMapTexture();

        mapImage = new NativeImage(
                TEXTURE_SIZE,
                TEXTURE_SIZE,
                false
        );

        mapTexture = new DynamicTexture(mapImage);

        mapTextureLocation =
                Minecraft.getInstance()
                        .getTextureManager()
                        .register("qpay_map_editor", mapTexture);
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

    private void updateMapTexture() {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;

        if (level == null || mapImage == null || mapTexture == null) {
            return;
        }

        for (int pixelZ = 0; pixelZ < TEXTURE_SIZE; pixelZ++) {
            for (int pixelX = 0; pixelX < TEXTURE_SIZE; pixelX++) {

                int worldX = (int) Math.floor(
                        centerX
                                + (pixelX + 0.5 - TEXTURE_SIZE / 2.0)
                                * blocksPerTexturePixel
                );

                int worldZ = (int) Math.floor(
                        centerZ
                                + (pixelZ + 0.5 - TEXTURE_SIZE / 2.0)
                                * blocksPerTexturePixel
                );

                BlockPos checkPosition = new BlockPos(
                        worldX,
                        level.getMinBuildHeight(),
                        worldZ
                );

                if (!level.hasChunkAt(checkPosition)) {
                    setPixel(pixelX, pixelZ, 55, 55, 61);
                    continue;
                }

                int surfaceY = level.getHeight(
                        Heightmap.Types.WORLD_SURFACE,
                        worldX,
                        worldZ
                ) - 1;

                BlockPos surfacePosition = new BlockPos(
                        worldX,
                        surfaceY,
                        worldZ
                );

                BlockState state = level.getBlockState(surfacePosition);

                int color = state.getMapColor(
                        level,
                        surfacePosition
                ).col;

                setPixel(
                        pixelX,
                        pixelZ,
                        (color >> 16) & 255,
                        (color >> 8) & 255,
                        color & 255
                );
            }
        }

        mapTexture.upload();
    }

    private void setPixel(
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

    @Override
    public void tick() {
        super.tick();

        textureUpdateTimer++;

        if (textureUpdateTimer >= 10) {
            textureUpdateTimer = 0;
            updateMapTexture();
        }

        if (roadNameField != null) {
            roadNameField.tick();
        }
    }

    private double getWorldUnitsPerScreenPixelX() {
        return blocksPerTexturePixel
                * TEXTURE_SIZE
                / Math.max(1.0, mapWidth);
    }

    private double getWorldUnitsPerScreenPixelZ() {
        return blocksPerTexturePixel
                * TEXTURE_SIZE
                / Math.max(1.0, mapHeight);
    }

    private double screenToWorldX(double screenX) {
        return centerX
                + (screenX - (mapX + mapWidth / 2.0))
                * getWorldUnitsPerScreenPixelX();
    }

    private double screenToWorldZ(double screenY) {
        return centerZ
                + (screenY - (mapY + mapHeight / 2.0))
                * getWorldUnitsPerScreenPixelZ();
    }

    private double worldToScreenX(double worldX) {
        return mapX + mapWidth / 2.0
                + (worldX - centerX)
                / getWorldUnitsPerScreenPixelX();
    }

    private double worldToScreenZ(double worldZ) {
        return mapY + mapHeight / 2.0
                + (worldZ - centerZ)
                / getWorldUnitsPerScreenPixelZ();
    }

    private boolean isInsideMap(double mouseX, double mouseY) {
        return mouseX >= mapX
                && mouseX <= mapX + mapWidth
                && mouseY >= mapY
                && mouseY <= mapY + mapHeight;
    }

    private void addRoadPoint(double mouseX, double mouseY) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            status = "Редактор доступен только в Верхнем мире";
            return;
        }

        if (selectingRoad) {
            selectObjectAt(mouseX, mouseY);
            return;
        }

        int worldX = (int) Math.floor(screenToWorldX(mouseX));
        int worldZ = (int) Math.floor(screenToWorldZ(mouseY));

        BlockPos checkPosition = new BlockPos(
                worldX,
                minecraft.level.getMinBuildHeight(),
                worldZ
        );

        if (!minecraft.level.hasChunkAt(checkPosition)) {
            status = "Эта область ещё не загружена";
            return;
        }

        int surfaceY = minecraft.level.getHeight(
                Heightmap.Types.WORLD_SURFACE,
                worldX,
                worldZ
        ) - 1;

        BlockPos position = new BlockPos(
                worldX,
                surfaceY,
                worldZ
        );

        if (pendingIntersection) {
            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.addIntersection(position)
            );

            pendingIntersection = false;
            status = "Запрос на создание перекрёстка отправлен";
            return;
        }

        if (roadPoints.size() >= 12) {
            status = "Максимум 12 точек";
            return;
        }

        if (!roadPoints.isEmpty()
                && roadPoints.get(roadPoints.size() - 1).getX() == worldX
                && roadPoints.get(roadPoints.size() - 1).getZ() == worldZ) {
            status = "Эта точка совпадает с предыдущей";
            return;
        }

        roadPoints.add(position);

        status = "Добавлена точка: X "
                + worldX
                + " / Z "
                + worldZ;
    }

    private void removeNearestPoint(double mouseX, double mouseY) {
        if (roadPoints.isEmpty()) {
            status = "Нет точек для удаления";
            return;
        }

        int nearestIndex = -1;
        double nearestDistance = Double.MAX_VALUE;

        for (int i = 0; i < roadPoints.size(); i++) {
            BlockPos point = roadPoints.get(i);

            double dx = worldToScreenX(point.getX() + 0.5) - mouseX;
            double dz = worldToScreenZ(point.getZ() + 0.5) - mouseY;

            double distance = dx * dx + dz * dz;

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestIndex = i;
            }
        }

        if (nearestIndex >= 0 && nearestDistance <= 18 * 18) {
            roadPoints.remove(nearestIndex);
            status = "Точка удалена";
        } else {
            status = "Рядом нет точки для удаления";
        }
    }

    private void saveRoad() {
        if (roadPoints.size() < 2) {
            status = "Для дороги нужны минимум 2 точки";
            return;
        }

        String name = roadNameField.getValue().trim();

        if (name.isEmpty()) {
            status = "Введите название дороги";
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            status = "Дороги можно создавать только в Верхнем мире";
            return;
        }

        QPayNetwork.sendQMapsAction(
                QMapsActionPacket.createRoad(
                        name,
                        oneWay,
                        new ArrayList<>(roadPoints)
                )
        );

        roadPoints.clear();
        roadNameField.setValue("");

        status = "Запрос на сохранение дороги отправлен";
    }

    private void selectObjectAt(double mouseX, double mouseY) {
        ClientQMapsData.RoadView nearestRoad = null;
        BlockPos nearestIntersection = null;

        double nearestRoadDistance = Double.MAX_VALUE;
        double nearestIntersectionDistance = Double.MAX_VALUE;

        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<BlockPos> points = road.getPoints();

            for (int i = 1; i < points.size(); i++) {
                BlockPos first = points.get(i - 1);
                BlockPos second = points.get(i);

                double x1 = worldToScreenX(first.getX() + 0.5);
                double y1 = worldToScreenZ(first.getZ() + 0.5);

                double x2 = worldToScreenX(second.getX() + 0.5);
                double y2 = worldToScreenZ(second.getZ() + 0.5);

                double distance = distanceToSegment(
                        mouseX,
                        mouseY,
                        x1,
                        y1,
                        x2,
                        y2
                );

                if (distance < nearestRoadDistance) {
                    nearestRoadDistance = distance;
                    nearestRoad = road;
                }
            }
        }

        for (BlockPos intersection : ClientQMapsData.getIntersections()) {
            double x = worldToScreenX(intersection.getX() + 0.5);
            double y = worldToScreenZ(intersection.getZ() + 0.5);

            double distance = Math.hypot(
                    mouseX - x,
                    mouseY - y
            );

            if (distance < nearestIntersectionDistance) {
                nearestIntersectionDistance = distance;
                nearestIntersection = intersection;
            }
        }

        boolean roadIsCloser =
                nearestRoad != null
                        && nearestRoadDistance <= 12.0
                        && nearestRoadDistance <= nearestIntersectionDistance;

        boolean intersectionIsCloser =
                nearestIntersection != null
                        && nearestIntersectionDistance <= 12.0
                        && nearestIntersectionDistance < nearestRoadDistance;

        if (intersectionIsCloser) {
            selectedIntersection = nearestIntersection.immutable();
            selectedRoadId = -1L;

            status = "Выбран перекрёсток: X "
                    + selectedIntersection.getX()
                    + " / Z "
                    + selectedIntersection.getZ();

        } else if (roadIsCloser) {
            selectedRoadId = nearestRoad.getId();
            selectedIntersection = null;

            status = "Выбрана дорога: " + nearestRoad.getName();

        } else {
            selectedRoadId = -1L;
            selectedIntersection = null;
            status = "Рядом нет сохранённого объекта";
        }
    }

    private double distanceToSegment(
            double px,
            double py,
            double x1,
            double y1,
            double x2,
            double y2
    ) {
        double dx = x2 - x1;
        double dy = y2 - y1;

        double lengthSquared = dx * dx + dy * dy;

        if (lengthSquared <= 0.0001) {
            return Math.hypot(px - x1, py - y1);
        }

        double t = (
                (px - x1) * dx
                        + (py - y1) * dy
        ) / lengthSquared;

        t = Math.max(0.0, Math.min(1.0, t));

        double nearestX = x1 + t * dx;
        double nearestY = y1 + t * dy;

        return Math.hypot(
                px - nearestX,
                py - nearestY
        );
    }

    private void deleteSelectedObject() {
        if (selectedRoadId > 0L) {
            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.deleteRoad(selectedRoadId)
            );

            selectedRoadId = -1L;
            selectedIntersection = null;
            selectingRoad = false;

            status = "Запрос на удаление дороги отправлен";
            return;
        }

        if (selectedIntersection != null) {
            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.deleteIntersection(
                            selectedIntersection
                    )
            );

            selectedIntersection = null;
            selectingRoad = false;

            status = "Запрос на удаление перекрёстка отправлен";
            return;
        }

        status = "Сначала выберите дорогу или перекрёсток";
    }

    private void drawMap(PoseStack poseStack) {
        fill(
                poseStack,
                mapX - 1,
                mapY - 1,
                mapX + mapWidth + 1,
                mapY + mapHeight + 1,
                0xFF101010
        );

        if (mapTextureLocation == null) {
            return;
        }

        RenderSystem.setShaderTexture(0, mapTextureLocation);

        blit(
                poseStack,
                mapX,
                mapY,
                mapWidth,
                mapHeight,
                0,
                0,
                TEXTURE_SIZE,
                TEXTURE_SIZE,
                TEXTURE_SIZE,
                TEXTURE_SIZE
        );

        drawSavedRoads(poseStack);
        drawIntersections(poseStack);
        drawRoadLines(poseStack);
        drawRoadPoints(poseStack);
        drawPlayerPosition(poseStack);
    }

    private void drawSavedRoads(PoseStack poseStack) {
        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<BlockPos> points = road.getPoints();

            int color;

            if (road.getId() == selectedRoadId) {
                color = 0xFFFF783E;
            } else if (road.isOneWay()) {
                color = 0xFF42D8D8;
            } else {
                color = 0xFF559BFF;
            }

            for (int i = 1; i < points.size(); i++) {
                BlockPos first = points.get(i - 1);
                BlockPos second = points.get(i);

                drawLine(
                        poseStack,
                        (int) worldToScreenX(first.getX() + 0.5),
                        (int) worldToScreenZ(first.getZ() + 0.5),
                        (int) worldToScreenX(second.getX() + 0.5),
                        (int) worldToScreenZ(second.getZ() + 0.5),
                        color
                );
            }

            if (!points.isEmpty()) {
                BlockPos first = points.get(0);

                int x = (int) worldToScreenX(first.getX() + 0.5);
                int y = (int) worldToScreenZ(first.getZ() + 0.5);

                if (x >= mapX && x <= mapX + mapWidth
                        && y >= mapY && y <= mapY + mapHeight) {
                    fill(
                            poseStack,
                            x - 3,
                            y - 3,
                            x + 4,
                            y + 4,
                            color
                    );
                }
            }
        }
    }

    private void drawIntersections(PoseStack poseStack) {
        for (BlockPos point : ClientQMapsData.getIntersections()) {
            int x = (int) worldToScreenX(point.getX() + 0.5);
            int y = (int) worldToScreenZ(point.getZ() + 0.5);

            if (x < mapX - 6 || x > mapX + mapWidth + 6
                    || y < mapY - 6 || y > mapY + mapHeight + 6) {
                continue;
            }

            int color = selectedIntersection != null
                    && selectedIntersection.equals(point)
                    ? 0xFFFF783E
                    : 0xFFFFD34D;

            fill(
                    poseStack,
                    x - 5,
                    y - 5,
                    x + 6,
                    y + 6,
                    0xFF161616
            );

            fill(
                    poseStack,
                    x - 3,
                    y - 3,
                    x + 4,
                    y + 4,
                    color
            );
        }
    }

    private void drawRoadLines(PoseStack poseStack) {
        for (int i = 1; i < roadPoints.size(); i++) {
            BlockPos first = roadPoints.get(i - 1);
            BlockPos second = roadPoints.get(i);

            drawLine(
                    poseStack,
                    (int) worldToScreenX(first.getX() + 0.5),
                    (int) worldToScreenZ(first.getZ() + 0.5),
                    (int) worldToScreenX(second.getX() + 0.5),
                    (int) worldToScreenZ(second.getZ() + 0.5),
                    0xFFFFD34D
            );
        }
    }

    private void drawRoadPoints(PoseStack poseStack) {
        for (int i = 0; i < roadPoints.size(); i++) {
            BlockPos point = roadPoints.get(i);

            int x = (int) worldToScreenX(point.getX() + 0.5);
            int y = (int) worldToScreenZ(point.getZ() + 0.5);

            if (x < mapX - 6 || x > mapX + mapWidth + 6
                    || y < mapY - 6 || y > mapY + mapHeight + 6) {
                continue;
            }

            fill(
                    poseStack,
                    x - 5,
                    y - 5,
                    x + 6,
                    y + 6,
                    0xFF161616
            );

            fill(
                    poseStack,
                    x - 3,
                    y - 3,
                    x + 4,
                    y + 4,
                    i == 0 ? 0xFF45DD75 : 0xFFFFD34D
            );

            drawCenteredString(
                    poseStack,
                    font,
                    String.valueOf(i + 1),
                    x,
                    y - 15,
                    0xFFFFFFFF
            );
        }
    }

    private void drawPlayerPosition(PoseStack poseStack) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.level == null) {
            return;
        }

        if (minecraft.level.dimension() != Level.OVERWORLD) {
            return;
        }

        double playerX = minecraft.player.getX();
        double playerZ = minecraft.player.getZ();

        int markerX = (int) worldToScreenX(playerX);
        int markerY = (int) worldToScreenZ(playerZ);

        boolean visible =
                markerX >= mapX + 5
                        && markerX <= mapX + mapWidth - 5
                        && markerY >= mapY + 5
                        && markerY <= mapY + mapHeight - 5;

        if (!visible) {
            return;
        }

        fill(
                poseStack,
                markerX - 7,
                markerY - 7,
                markerX + 8,
                markerY + 8,
                0xFF101010
        );

        fill(
                poseStack,
                markerX - 5,
                markerY - 5,
                markerX + 6,
                markerY + 6,
                0xFFFFFFFF
        );

        fill(
                poseStack,
                markerX - 3,
                markerY - 3,
                markerX + 4,
                markerY + 4,
                0xFF36E66B
        );

        double yawRadians = Math.toRadians(
                minecraft.player.getYRot()
        );

        double directionX = -Math.sin(yawRadians);
        double directionZ = Math.cos(yawRadians);

        int arrowX = markerX + (int) Math.round(directionX * 14);
        int arrowY = markerY + (int) Math.round(directionZ * 14);

        drawLine(
                poseStack,
                markerX,
                markerY,
                arrowX,
                arrowY,
                0xFFFFFFFF
        );
    }

    private void drawLine(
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
            if (x1 >= mapX && x1 < mapX + mapWidth
                    && y1 >= mapY && y1 < mapY + mapHeight) {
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

    private void drawButton(
            PoseStack poseStack,
            int x,
            int y,
            int buttonWidth,
            int buttonHeight,
            String text,
            int mouseX,
            int mouseY,
            boolean active
    ) {
        boolean hovered =
                mouseX >= x
                        && mouseX <= x + buttonWidth
                        && mouseY >= y
                        && mouseY <= y + buttonHeight;

        int color = active
                ? 0xFF287B55
                : hovered
                ? 0xFF555B66
                : 0xFF353941;

        fill(
                poseStack,
                x,
                y,
                x + buttonWidth,
                y + buttonHeight,
                color
        );

        drawCenteredString(
                poseStack,
                font,
                text,
                x + buttonWidth / 2,
                y + 6,
                0xFFFFFFFF
        );
    }

    private void renderPanel(
            PoseStack poseStack,
            int mouseX,
            int mouseY
    ) {
        fill(
                poseStack,
                panelX,
                panelTop,
                width - 8,
                height - 8,
                0xFF252A32
        );

        drawString(
                poseStack,
                font,
                "ПАРАМЕТРЫ",
                panelX + 8,
                panelTop + 9,
                0xFFFFFFFF
        );

        drawString(
                poseStack,
                font,
                "Точек: " + roadPoints.size() + "/12",
                panelX + 8,
                panelTop + 58,
                0xFFFFD34D
        );

        drawString(
                poseStack,
                font,
                "Тип дороги:",
                panelX + 8,
                panelTop + 77,
                0xFFCCCCCC
        );

        int buttonWidth = panelWidth - 16;
        int buttonHeight = 21;

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(0),
                buttonWidth,
                buttonHeight,
                oneWay ? "Односторонняя" : "Двусторонняя",
                mouseX,
                mouseY,
                oneWay
        );

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(1),
                buttonWidth,
                buttonHeight,
                "Убрать последнюю",
                mouseX,
                mouseY,
                false
        );

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(2),
                buttonWidth,
                buttonHeight,
                "Очистить точки",
                mouseX,
                mouseY,
                false
        );

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(3),
                buttonWidth,
                buttonHeight,
                "Перекрёсток",
                mouseX,
                mouseY,
                pendingIntersection
        );

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(4),
                buttonWidth,
                buttonHeight,
                "Сохранить дорогу",
                mouseX,
                mouseY,
                false
        );

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(5),
                buttonWidth,
                buttonHeight,
                "Назад",
                mouseX,
                mouseY,
                false
        );

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(6),
                buttonWidth,
                buttonHeight,
                selectingRoad ? "Выбор: включён" : "Выбрать объект",
                mouseX,
                mouseY,
                selectingRoad
        );

        boolean hasSelection =
                selectedRoadId > 0L || selectedIntersection != null;

        drawButton(
                poseStack,
                panelX + 8,
                getButtonY(7),
                buttonWidth,
                buttonHeight,
                "Удалить объект",
                mouseX,
                mouseY,
                hasSelection
        );

        if (selectedRoadId > 0L) {
            drawString(
                    poseStack,
                    font,
                    "ID дороги: " + selectedRoadId,
                    panelX + 8,
                    getButtonY(7) + 22,
                    0xFFFFA06A
            );
        } else if (selectedIntersection != null) {
            drawString(
                    poseStack,
                    font,
                    "Перекрёсток выбран",
                    panelX + 8,
                    getButtonY(7) + 22,
                    0xFFFFA06A
            );
        }
    }

    private boolean clickPanel(double mouseX, double mouseY) {
        if (mouseX < panelX || mouseX > width - 8) {
            return false;
        }

        if (mouseY >= getButtonY(0)
                && mouseY <= getButtonY(0) + 21) {

            oneWay = !oneWay;

            status = oneWay
                    ? "Выбрана односторонняя дорога"
                    : "Выбрана двусторонняя дорога";

            return true;
        }

        if (mouseY >= getButtonY(1)
                && mouseY <= getButtonY(1) + 21) {

            if (!roadPoints.isEmpty()) {
                roadPoints.remove(roadPoints.size() - 1);
                status = "Последняя точка удалена";
            } else {
                status = "Нет точек для удаления";
            }

            return true;
        }

        if (mouseY >= getButtonY(2)
                && mouseY <= getButtonY(2) + 21) {

            roadPoints.clear();
            status = "Все точки удалены";
            return true;
        }

        if (mouseY >= getButtonY(3)
                && mouseY <= getButtonY(3) + 21) {

            pendingIntersection = !pendingIntersection;

            if (pendingIntersection) {
                selectingRoad = false;
                selectedRoadId = -1L;
                selectedIntersection = null;

                status = "Нажмите на карту, чтобы поставить перекрёсток";
            } else {
                status = "Режим перекрёстков выключен";
            }

            return true;
        }

        if (mouseY >= getButtonY(4)
                && mouseY <= getButtonY(4) + 21) {

            saveRoad();
            return true;
        }

        if (mouseY >= getButtonY(5)
                && mouseY <= getButtonY(5) + 21) {

            Minecraft.getInstance().setScreen(
                    new SmartphoneScreen(true)
            );

            return true;
        }

        if (mouseY >= getButtonY(6)
                && mouseY <= getButtonY(6) + 21) {

            selectingRoad = !selectingRoad;
            pendingIntersection = false;

            selectedRoadId = -1L;
            selectedIntersection = null;

            if (selectingRoad) {
                roadPoints.clear();
                status = "Нажмите на дорогу или перекрёсток";
            } else {
                status = "Режим выбора выключен";
            }

            return true;
        }

        if (mouseY >= getButtonY(7)
                && mouseY <= getButtonY(7) + 21) {

            deleteSelectedObject();
            return true;
        }

        return true;
    }

    @Override
    public void render(
            PoseStack poseStack,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        calculateLayout();

        fill(
                poseStack,
                0,
                0,
                width,
                height,
                0xFF17191D
        );

        fill(
                poseStack,
                0,
                0,
                width,
                24,
                0xFF252A32
        );

        drawString(
                poseStack,
                font,
                "QMAPS / РЕДАКТОР ДОРОГ",
                9,
                8,
                0xFFFFFFFF
        );

        drawString(
                poseStack,
                font,
                "Верхний мир",
                width - 95,
                8,
                0xFF70D98A
        );

        drawMap(poseStack);
        renderPanel(poseStack, mouseX, mouseY);

        drawString(
                poseStack,
                font,
                "Масштаб: " + String.format(
                        "%.2f",
                        blocksPerTexturePixel
                ),
                mapX + 5,
                mapY + 5,
                0xFFFFFFFF
        );

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player != null) {
            drawString(
                    poseStack,
                    font,
                    "X: " + (int) minecraft.player.getX()
                            + " Z: " + (int) minecraft.player.getZ(),
                    mapX + 5,
                    mapY + 17,
                    0xFF65F18A
            );
        }

        drawString(
                poseStack,
                font,
                status,
                mapX + 4,
                mapY + mapHeight - 10,
                0xFFFFFFFF
        );

        super.render(
                poseStack,
                mouseX,
                mouseY,
                partialTick
        );
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (button == 0) {
            if (clickPanel(mouseX, mouseY)) {
                return true;
            }

            if (isInsideMap(mouseX, mouseY)) {
                leftMouseDown = true;
                dragging = false;

                mouseStartX = mouseX;
                mouseStartY = mouseY;

                return true;
            }
        }

        if (button == 1 && isInsideMap(mouseX, mouseY)) {
            if (selectingRoad) {
                selectedRoadId = -1L;
                selectedIntersection = null;
                status = "Выбор объекта отменён";
            } else {
                removeNearestPoint(mouseX, mouseY);
            }

            return true;
        }

        return mouseX >= panelX;
    }

    @Override
    public boolean mouseDragged(
            double mouseX,
            double mouseY,
            int button,
            double dragX,
            double dragY
    ) {
        if (button == 0 && leftMouseDown) {
            double totalDistance = Math.hypot(
                    mouseX - mouseStartX,
                    mouseY - mouseStartY
            );

            if (totalDistance > 4) {
                dragging = true;
            }

            if (dragging) {
                centerX -= dragX * getWorldUnitsPerScreenPixelX();
                centerZ -= dragY * getWorldUnitsPerScreenPixelZ();

                textureUpdateTimer = 10;
            }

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
        if (button == 0 && leftMouseDown) {
            if (!dragging && isInsideMap(mouseX, mouseY)) {
                addRoadPoint(mouseX, mouseY);
            }

            leftMouseDown = false;
            dragging = false;

            return true;
        }

        return super.mouseReleased(
                mouseX,
                mouseY,
                button
        );
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double delta
    ) {
        if (!isInsideMap(mouseX, mouseY)) {
            return super.mouseScrolled(
                    mouseX,
                    mouseY,
                    delta
            );
        }

        double worldXBefore = screenToWorldX(mouseX);
        double worldZBefore = screenToWorldZ(mouseY);

        if (delta > 0) {
            blocksPerTexturePixel *= 0.8;
        } else {
            blocksPerTexturePixel *= 1.25;
        }

        blocksPerTexturePixel = Math.max(
                0.25,
                Math.min(32.0, blocksPerTexturePixel)
        );

        double worldXAfter = screenToWorldX(mouseX);
        double worldZAfter = screenToWorldZ(mouseY);

        centerX += worldXBefore - worldXAfter;
        centerZ += worldZBefore - worldZAfter;

        textureUpdateTimer = 10;

        return true;
    }

    @Override
    public boolean keyPressed(
            int keyCode,
            int scanCode,
            int modifiers
    ) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        if (keyCode == 256) {
            Minecraft.getInstance().setScreen(
                    new SmartphoneScreen(true)
            );

            return true;
        }

        return false;
    }

    @Override
    public void removed() {
        releaseMapTexture();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}