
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

    private int mapX, mapY, mapWidth, mapHeight;
    private int panelX, panelWidth, panelTop;

    private EditBox roadNameField;

    private boolean oneWay;
    private boolean pendingIntersection;
    private boolean selectingRoad;
    private boolean placingMapObject;

    private long selectedRoadId = -1L;
    private long selectedMapObjectId = -1L;
    private BlockPos selectedIntersection;

    private boolean leftMouseDown;
    private boolean dragging;
    private double mouseStartX, mouseStartY;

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
                font, panelX + 8, panelTop + 31,
                panelWidth - 16, 20,
                Component.literal("Название")
        );
        roadNameField.setMaxLength(48);
        roadNameField.setSuggestion("Название дороги / объекта");
        addRenderableWidget(roadNameField);

        createMapTexture();
        updateMapTexture();
    }

    private void calculateLayout() {
        panelTop = 31;
        mapX = 8;
        mapY = 31;
        panelWidth = Math.min(200, Math.max(175, width / 3));
        mapWidth = Math.max(100, width - panelWidth - 24);
        mapHeight = Math.max(100, height - 42);
        panelX = mapX + mapWidth + 8;
    }

    private int getButtonY(int index) {
        return panelTop + 96 + index * 27;
    }

    private void createMapTexture() {
        releaseMapTexture();
        mapImage = new NativeImage(TEXTURE_SIZE, TEXTURE_SIZE, false);
        mapTexture = new DynamicTexture(mapImage);
        mapTextureLocation = Minecraft.getInstance()
                .getTextureManager()
                .register("qpay_map_editor", mapTexture);
    }

    private void releaseMapTexture() {
        if (mapTextureLocation != null) {
            Minecraft.getInstance().getTextureManager()
                    .release(mapTextureLocation);
        }
        mapTextureLocation = null;
        mapTexture = null;
        mapImage = null;
    }

    private void updateMapTexture() {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null || mapImage == null || mapTexture == null) return;

        for (int z = 0; z < TEXTURE_SIZE; z++) {
            for (int x = 0; x < TEXTURE_SIZE; x++) {
                int worldX = (int) Math.floor(centerX
                        + (x + 0.5 - TEXTURE_SIZE / 2.0)
                        * blocksPerTexturePixel);
                int worldZ = (int) Math.floor(centerZ
                        + (z + 0.5 - TEXTURE_SIZE / 2.0)
                        * blocksPerTexturePixel);

                BlockPos check = new BlockPos(
                        worldX, level.getMinBuildHeight(), worldZ
                );
                if (!level.hasChunkAt(check)) {
                    setPixel(x, z, 55, 55, 61);
                    continue;
                }

                int surfaceY = level.getHeight(
                        Heightmap.Types.WORLD_SURFACE, worldX, worldZ
                ) - 1;
                BlockPos surface = new BlockPos(worldX, surfaceY, worldZ);
                BlockState state = level.getBlockState(surface);
                int color = state.getMapColor(level, surface).col;

                setPixel(x, z,
                        (color >> 16) & 255,
                        (color >> 8) & 255,
                        color & 255);
            }
        }
        mapTexture.upload();
    }

    private void setPixel(int x, int y, int red, int green, int blue) {
        int color = 0xFF000000
                | (blue & 255) << 16
                | (green & 255) << 8
                | (red & 255);
        mapImage.setPixelRGBA(x, y, color);
    }

    @Override
    public void tick() {
        super.tick();
        if (++textureUpdateTimer >= 10) {
            textureUpdateTimer = 0;
            updateMapTexture();
        }
        if (roadNameField != null) roadNameField.tick();
    }

    private double getWorldUnitsPerScreenPixelX() {
        return blocksPerTexturePixel * TEXTURE_SIZE / Math.max(1.0, mapWidth);
    }

    private double getWorldUnitsPerScreenPixelZ() {
        return blocksPerTexturePixel * TEXTURE_SIZE / Math.max(1.0, mapHeight);
    }

    private double screenToWorldX(double x) {
        return centerX + (x - (mapX + mapWidth / 2.0))
                * getWorldUnitsPerScreenPixelX();
    }

    private double screenToWorldZ(double y) {
        return centerZ + (y - (mapY + mapHeight / 2.0))
                * getWorldUnitsPerScreenPixelZ();
    }

    private double worldToScreenX(double x) {
        return mapX + mapWidth / 2.0
                + (x - centerX) / getWorldUnitsPerScreenPixelX();
    }

    private double worldToScreenZ(double z) {
        return mapY + mapHeight / 2.0
                + (z - centerZ) / getWorldUnitsPerScreenPixelZ();
    }

    private boolean isInsideMap(double x, double y) {
        return x >= mapX && x <= mapX + mapWidth
                && y >= mapY && y <= mapY + mapHeight;
    }

    private BlockPos getSurfacePosition(double mouseX, double mouseY) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return null;

        int x = (int) Math.floor(screenToWorldX(mouseX));
        int z = (int) Math.floor(screenToWorldZ(mouseY));
        BlockPos check = new BlockPos(
                x, minecraft.level.getMinBuildHeight(), z
        );

        if (!minecraft.level.hasChunkAt(check)) {
            status = "Эта область ещё не загружена";
            return null;
        }

        int y = minecraft.level.getHeight(
                Heightmap.Types.WORLD_SURFACE, x, z
        ) - 1;
        return new BlockPos(x, y, z);
    }

    private boolean isOverworld() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            status = "Редактор доступен только в Верхнем мире";
            return false;
        }
        return true;
    }

    private void addRoadPoint(double mouseX, double mouseY) {
        if (!isOverworld()) return;

        if (selectingRoad) {
            selectObjectAt(mouseX, mouseY);
            return;
        }

        BlockPos position = getSurfacePosition(mouseX, mouseY);
        if (position == null) return;

        if (placingMapObject) {
            String name = roadNameField.getValue().trim();
            if (name.isEmpty()) {
                status = "Сначала введите название объекта";
                return;
            }

            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.createMapObject(name, position)
            );
            roadNameField.setValue("");
            placingMapObject = false;
            status = "Запрос на размещение объекта отправлен";
            return;
        }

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

        if (!roadPoints.isEmpty()) {
            BlockPos last = roadPoints.get(roadPoints.size() - 1);
            if (last.getX() == position.getX()
                    && last.getZ() == position.getZ()) {
                status = "Эта точка совпадает с предыдущей";
                return;
            }
        }

        roadPoints.add(position);
        status = "Добавлена точка: X " + position.getX()
                + " / Z " + position.getZ();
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
        if (!isOverworld()) return;

        QPayNetwork.sendQMapsAction(
                QMapsActionPacket.createRoad(
                        name, oneWay, new ArrayList<>(roadPoints)
                )
        );
        roadPoints.clear();
        roadNameField.setValue("");
        status = "Запрос на сохранение дороги отправлен";
    }

    private double distanceToSegment(
            double px, double py,
            double x1, double y1, double x2, double y2
    ) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lengthSquared = dx * dx + dy * dy;
        if (lengthSquared <= 0.0001) {
            return Math.hypot(px - x1, py - y1);
        }
        double t = ((px - x1) * dx + (py - y1) * dy) / lengthSquared;
        t = Math.max(0.0, Math.min(1.0, t));
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    private void selectObjectAt(double mouseX, double mouseY) {
        ClientQMapsData.RoadView nearestRoad = null;
        BlockPos nearestIntersection = null;
        ClientQMapsData.MapObjectView nearestMapObject = null;

        double roadDistance = Double.MAX_VALUE;
        double intersectionDistance = Double.MAX_VALUE;
        double mapObjectDistance = Double.MAX_VALUE;

        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<BlockPos> points = road.getPoints();
            for (int i = 1; i < points.size(); i++) {
                BlockPos a = points.get(i - 1);
                BlockPos b = points.get(i);
                double distance = distanceToSegment(
                        mouseX, mouseY,
                        worldToScreenX(a.getX() + 0.5),
                        worldToScreenZ(a.getZ() + 0.5),
                        worldToScreenX(b.getX() + 0.5),
                        worldToScreenZ(b.getZ() + 0.5)
                );
                if (distance < roadDistance) {
                    roadDistance = distance;
                    nearestRoad = road;
                }
            }
        }

        for (BlockPos point : ClientQMapsData.getIntersections()) {
            double distance = Math.hypot(
                    mouseX - worldToScreenX(point.getX() + 0.5),
                    mouseY - worldToScreenZ(point.getZ() + 0.5)
            );
            if (distance < intersectionDistance) {
                intersectionDistance = distance;
                nearestIntersection = point;
            }
        }

        for (ClientQMapsData.MapObjectView object :
                ClientQMapsData.getMapObjects()) {
            BlockPos point = object.getPosition();
            double distance = Math.hypot(
                    mouseX - worldToScreenX(point.getX() + 0.5),
                    mouseY - worldToScreenZ(point.getZ() + 0.5)
            );
            if (distance < mapObjectDistance) {
                mapObjectDistance = distance;
                nearestMapObject = object;
            }
        }

        double minimum = 12.0;
        selectedRoadId = -1L;
        selectedIntersection = null;
        selectedMapObjectId = -1L;

        if (nearestMapObject != null
                && mapObjectDistance <= minimum
                && mapObjectDistance <= roadDistance
                && mapObjectDistance <= intersectionDistance) {
            selectedMapObjectId = nearestMapObject.getId();
            status = "Выбран объект: " + nearestMapObject.getName();
        } else if (nearestIntersection != null
                && intersectionDistance <= minimum
                && intersectionDistance < roadDistance) {
            selectedIntersection = nearestIntersection.immutable();
            status = "Выбран перекрёсток: X "
                    + selectedIntersection.getX()
                    + " / Z " + selectedIntersection.getZ();
        } else if (nearestRoad != null && roadDistance <= minimum) {
            selectedRoadId = nearestRoad.getId();
            status = "Выбрана дорога: " + nearestRoad.getName();
        } else {
            status = "Рядом нет сохранённого объекта";
        }
    }

    private void deleteSelectedObject() {
        if (selectedMapObjectId > 0L) {
            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.deleteMapObject(selectedMapObjectId)
            );
            selectedMapObjectId = -1L;
            status = "Запрос на удаление объекта отправлен";
            return;
        }

        if (selectedRoadId > 0L) {
            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.deleteRoad(selectedRoadId)
            );
            selectedRoadId = -1L;
            status = "Запрос на удаление дороги отправлен";
            return;
        }

        if (selectedIntersection != null) {
            QPayNetwork.sendQMapsAction(
                    QMapsActionPacket.deleteIntersection(selectedIntersection)
            );
            selectedIntersection = null;
            status = "Запрос на удаление перекрёстка отправлен";
            return;
        }

        status = "Сначала выберите объект, дорогу или перекрёсток";
    }

    private void drawLine(
            PoseStack poseStack,
            int x1, int y1, int x2, int y2, int color
    ) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        if (dx > mapWidth * 2 || dy > mapHeight * 2) return;

        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int error = dx - dy;

        while (true) {
            if (x1 >= mapX && x1 < mapX + mapWidth
                    && y1 >= mapY && y1 < mapY + mapHeight) {
                fill(poseStack, x1 - 1, y1 - 1, x1 + 2, y1 + 2, color);
            }
            if (x1 == x2 && y1 == y2) break;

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

    private void drawMapObjects(PoseStack poseStack) {
        for (ClientQMapsData.MapObjectView object :
                ClientQMapsData.getMapObjects()) {
            BlockPos point = object.getPosition();
            int x = (int) worldToScreenX(point.getX() + 0.5);
            int y = (int) worldToScreenZ(point.getZ() + 0.5);

            if (x < mapX - 70 || x > mapX + mapWidth + 70
                    || y < mapY - 15 || y > mapY + mapHeight + 15) {
                continue;
            }

            boolean selected = object.getId() == selectedMapObjectId;
            int size = selected ? 7 : 6;

            fill(poseStack, x - size - 1, y - size - 1,
                    x + size + 1, y + size + 1, 0xFF111111);
            fill(poseStack, x - size, y - size,
                    x + size, y + size, 0xFFFFFFFF);
            fill(poseStack, x - 3, y - 3,
                    x + 3, y + 3, 0xFF111111);

            String name = object.getName();
            int textWidth = font.width(name);
            int labelX = x + 9;
            int labelY = y - 5;

            fill(poseStack, labelX - 2, labelY - 2,
                    labelX + textWidth + 2, labelY + 10, 0xCC111111);
            drawString(poseStack, font, name,
                    labelX, labelY, 0xFFFFFFFF);
        }
    }

    private void drawSavedRoads(PoseStack poseStack) {
        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<BlockPos> points = road.getPoints();
            int color = road.getId() == selectedRoadId
                    ? 0xFFFF783E
                    : road.isOneWay() ? 0xFF42D8D8 : 0xFF559BFF;

            for (int i = 1; i < points.size(); i++) {
                BlockPos a = points.get(i - 1);
                BlockPos b = points.get(i);
                drawLine(poseStack,
                        (int) worldToScreenX(a.getX() + 0.5),
                        (int) worldToScreenZ(a.getZ() + 0.5),
                        (int) worldToScreenX(b.getX() + 0.5),
                        (int) worldToScreenZ(b.getZ() + 0.5),
                        color);
            }
        }
    }

    private void drawIntersections(PoseStack poseStack) {
        for (BlockPos point : ClientQMapsData.getIntersections()) {
            int x = (int) worldToScreenX(point.getX() + 0.5);
            int y = (int) worldToScreenZ(point.getZ() + 0.5);
            if (x < mapX - 6 || x > mapX + mapWidth + 6
                    || y < mapY - 6 || y > mapY + mapHeight + 6) continue;

            int color = selectedIntersection != null
                    && selectedIntersection.equals(point)
                    ? 0xFFFF783E : 0xFFFFD34D;

            fill(poseStack, x - 5, y - 5, x + 6, y + 6, 0xFF161616);
            fill(poseStack, x - 3, y - 3, x + 4, y + 4, color);
        }
    }

    private void drawRoadPoints(PoseStack poseStack) {
        for (int i = 0; i < roadPoints.size(); i++) {
            BlockPos point = roadPoints.get(i);
            int x = (int) worldToScreenX(point.getX() + 0.5);
            int y = (int) worldToScreenZ(point.getZ() + 0.5);
            if (x < mapX - 6 || x > mapX + mapWidth + 6
                    || y < mapY - 6 || y > mapY + mapHeight + 6) continue;

            fill(poseStack, x - 5, y - 5, x + 6, y + 6, 0xFF161616);
            fill(poseStack, x - 3, y - 3, x + 4, y + 4,
                    i == 0 ? 0xFF45DD75 : 0xFFFFD34D);
            drawCenteredString(poseStack, font, String.valueOf(i + 1),
                    x, y - 15, 0xFFFFFFFF);
        }
    }

    private void drawPlayerPosition(PoseStack poseStack) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) return;

        int x = (int) worldToScreenX(minecraft.player.getX());
        int y = (int) worldToScreenZ(minecraft.player.getZ());
        if (x < mapX + 5 || x > mapX + mapWidth - 5
                || y < mapY + 5 || y > mapY + mapHeight - 5) return;

        fill(poseStack, x - 7, y - 7, x + 8, y + 8, 0xFF101010);
        fill(poseStack, x - 5, y - 5, x + 6, y + 6, 0xFFFFFFFF);
        fill(poseStack, x - 3, y - 3, x + 4, y + 4, 0xFF36E66B);

        double yaw = Math.toRadians(minecraft.player.getYRot());
        int arrowX = x + (int) Math.round(-Math.sin(yaw) * 14);
        int arrowY = y + (int) Math.round(Math.cos(yaw) * 14);
        drawLine(poseStack, x, y, arrowX, arrowY, 0xFFFFFFFF);
    }

    private void drawMap(PoseStack poseStack) {
        fill(poseStack, mapX - 1, mapY - 1,
                mapX + mapWidth + 1, mapY + mapHeight + 1, 0xFF101010);

        if (mapTextureLocation != null) {
            RenderSystem.setShaderTexture(0, mapTextureLocation);
            blit(poseStack, mapX, mapY, mapWidth, mapHeight,
                    0, 0, TEXTURE_SIZE, TEXTURE_SIZE,
                    TEXTURE_SIZE, TEXTURE_SIZE);
        }

        drawSavedRoads(poseStack);
        drawIntersections(poseStack);
        drawMapObjects(poseStack);

        for (int i = 1; i < roadPoints.size(); i++) {
            BlockPos a = roadPoints.get(i - 1);
            BlockPos b = roadPoints.get(i);
            drawLine(poseStack,
                    (int) worldToScreenX(a.getX() + 0.5),
                    (int) worldToScreenZ(a.getZ() + 0.5),
                    (int) worldToScreenX(b.getX() + 0.5),
                    (int) worldToScreenZ(b.getZ() + 0.5),
                    0xFFFFD34D);
        }

        drawRoadPoints(poseStack);
        drawPlayerPosition(poseStack);
    }

    private void drawButton(
            PoseStack poseStack, int x, int y,
            int buttonWidth, int buttonHeight, String text,
            int mouseX, int mouseY, boolean active
    ) {
        boolean hovered = mouseX >= x && mouseX <= x + buttonWidth
                && mouseY >= y && mouseY <= y + buttonHeight;
        int color = active ? 0xFF287B55
                : hovered ? 0xFF555B66 : 0xFF353941;
        fill(poseStack, x, y, x + buttonWidth, y + buttonHeight, color);
        drawCenteredString(poseStack, font, text,
                x + buttonWidth / 2, y + 6, 0xFFFFFFFF);
    }

    private void renderPanel(PoseStack poseStack, int mouseX, int mouseY) {
        fill(poseStack, panelX, panelTop, width - 8, height - 8, 0xFF252A32);
        drawString(poseStack, font, "ПАРАМЕТРЫ",
                panelX + 8, panelTop + 9, 0xFFFFFFFF);
        drawString(poseStack, font, "Точек: " + roadPoints.size() + "/12",
                panelX + 8, panelTop + 58, 0xFFFFD34D);
        drawString(poseStack, font, "Тип дороги:",
                panelX + 8, panelTop + 77, 0xFFCCCCCC);

        int bw = panelWidth - 16;
        int bh = 21;

        drawButton(poseStack, panelX + 8, getButtonY(0), bw, bh,
                oneWay ? "Односторонняя" : "Двусторонняя",
                mouseX, mouseY, oneWay);
        drawButton(poseStack, panelX + 8, getButtonY(1), bw, bh,
                "Убрать последнюю", mouseX, mouseY, false);
        drawButton(poseStack, panelX + 8, getButtonY(2), bw, bh,
                "Очистить точки", mouseX, mouseY, false);
        drawButton(poseStack, panelX + 8, getButtonY(3), bw, bh,
                "Перекрёсток", mouseX, mouseY, pendingIntersection);
        drawButton(poseStack, panelX + 8, getButtonY(4), bw, bh,
                "Сохранить дорогу", mouseX, mouseY, false);
        drawButton(poseStack, panelX + 8, getButtonY(5), bw, bh,
                "Назад", mouseX, mouseY, false);
        drawButton(poseStack, panelX + 8, getButtonY(6), bw, bh,
                selectingRoad ? "Выбор: включён" : "Выбрать объект",
                mouseX, mouseY, selectingRoad);

        boolean hasSelection = selectedRoadId > 0L
                || selectedIntersection != null || selectedMapObjectId > 0L;
        drawButton(poseStack, panelX + 8, getButtonY(7), bw, bh,
                "Удалить выбранное", mouseX, mouseY, hasSelection);
        drawButton(poseStack, panelX + 8, getButtonY(8), bw, bh,
                placingMapObject ? "Объект: нажмите на карту" : "Объект",
                mouseX, mouseY, placingMapObject);

        if (selectedMapObjectId > 0L) {
            drawString(poseStack, font, "Выбран объект ID: "
                    + selectedMapObjectId, panelX + 8,
                    getButtonY(8) + 22, 0xFFFFA06A);
        } else if (selectedRoadId > 0L) {
            drawString(poseStack, font, "ID дороги: " + selectedRoadId,
                    panelX + 8, getButtonY(8) + 22, 0xFFFFA06A);
        } else if (selectedIntersection != null) {
            drawString(poseStack, font, "Перекрёсток выбран",
                    panelX + 8, getButtonY(8) + 22, 0xFFFFA06A);
        }
    }

    private boolean clickPanel(double mouseX, double mouseY) {
        if (mouseX < panelX || mouseX > width - 8) return false;

        if (mouseY >= getButtonY(0) && mouseY <= getButtonY(0) + 21) {
            oneWay = !oneWay;
            status = oneWay ? "Выбрана односторонняя дорога"
                    : "Выбрана двусторонняя дорога";
            return true;
        }
        if (mouseY >= getButtonY(1) && mouseY <= getButtonY(1) + 21) {
            if (!roadPoints.isEmpty()) {
                roadPoints.remove(roadPoints.size() - 1);
                status = "Последняя точка удалена";
            } else status = "Нет точек для удаления";
            return true;
        }
        if (mouseY >= getButtonY(2) && mouseY <= getButtonY(2) + 21) {
            roadPoints.clear();
            status = "Все точки удалены";
            return true;
        }
        if (mouseY >= getButtonY(3) && mouseY <= getButtonY(3) + 21) {
            pendingIntersection = !pendingIntersection;
            placingMapObject = false;
            selectingRoad = false;
            status = pendingIntersection
                    ? "Нажмите на карту, чтобы поставить перекрёсток"
                    : "Режим перекрёстков выключен";
            return true;
        }
        if (mouseY >= getButtonY(4) && mouseY <= getButtonY(4) + 21) {
            saveRoad();
            return true;
        }
        if (mouseY >= getButtonY(5) && mouseY <= getButtonY(5) + 21) {
            Minecraft.getInstance().setScreen(new SmartphoneScreen(true));
            return true;
        }
        if (mouseY >= getButtonY(6) && mouseY <= getButtonY(6) + 21) {
            selectingRoad = !selectingRoad;
            pendingIntersection = false;
            placingMapObject = false;
            selectedRoadId = -1L;
            selectedIntersection = null;
            selectedMapObjectId = -1L;
            if (selectingRoad) {
                roadPoints.clear();
                status = "Нажмите на дорогу, объект или перекрёсток";
            } else status = "Режим выбора выключен";
            return true;
        }
        if (mouseY >= getButtonY(7) && mouseY <= getButtonY(7) + 21) {
            deleteSelectedObject();
            return true;
        }
        if (mouseY >= getButtonY(8) && mouseY <= getButtonY(8) + 21) {
            placingMapObject = !placingMapObject;
            pendingIntersection = false;
            selectingRoad = false;
            selectedRoadId = -1L;
            selectedIntersection = null;
            selectedMapObjectId = -1L;
            if (placingMapObject) {
                roadNameField.setSuggestion("Название объекта");
                status = "Введите название и нажмите на карту";
            } else {
                roadNameField.setSuggestion("Название дороги / объекта");
                status = "Режим размещения объектов выключен";
            }
            return true;
        }
        return true;
    }

    @Override
    public void render(PoseStack poseStack, int mouseX, int mouseY,
                       float partialTick) {
        calculateLayout();
        fill(poseStack, 0, 0, width, height, 0xFF17191D);
        fill(poseStack, 0, 0, width, 24, 0xFF252A32);
        drawString(poseStack, font, "QMAPS / РЕДАКТОР КАРТЫ",
                9, 8, 0xFFFFFFFF);
        drawString(poseStack, font, "Верхний мир",
                width - 95, 8, 0xFF70D98A);

        drawMap(poseStack);
        renderPanel(poseStack, mouseX, mouseY);

        drawString(poseStack, font, "Масштаб: "
                + String.format("%.2f", blocksPerTexturePixel),
                mapX + 5, mapY + 5, 0xFFFFFFFF);

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            drawString(poseStack, font,
                    "X: " + (int) minecraft.player.getX()
                            + " Z: " + (int) minecraft.player.getZ(),
                    mapX + 5, mapY + 17, 0xFF65F18A);
        }

        drawString(poseStack, font, status,
                mapX + 4, mapY + mapHeight - 10, 0xFFFFFFFF);
        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;

        if (button == 0) {
            if (clickPanel(mouseX, mouseY)) return true;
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
                selectedMapObjectId = -1L;
                status = "Выбор объекта отменён";
            } else {
                removeNearestPoint(mouseX, mouseY);
            }
            return true;
        }

        return mouseX >= panelX;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                double dragX, double dragY) {
        if (button == 0 && leftMouseDown) {
            if (Math.hypot(mouseX - mouseStartX, mouseY - mouseStartY) > 4) {
                dragging = true;
            }
            if (dragging) {
                centerX -= dragX * getWorldUnitsPerScreenPixelX();
                centerZ -= dragY * getWorldUnitsPerScreenPixelZ();
                textureUpdateTimer = 10;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && leftMouseDown) {
            if (!dragging && isInsideMap(mouseX, mouseY)) {
                addRoadPoint(mouseX, mouseY);
            }
            leftMouseDown = false;
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!isInsideMap(mouseX, mouseY)) {
            return super.mouseScrolled(mouseX, mouseY, delta);
        }

        double beforeX = screenToWorldX(mouseX);
        double beforeZ = screenToWorldZ(mouseY);

        blocksPerTexturePixel *= delta > 0 ? 0.8 : 1.25;
        blocksPerTexturePixel = Math.max(0.25,
                Math.min(32.0, blocksPerTexturePixel));

        centerX += beforeX - screenToWorldX(mouseX);
        centerZ += beforeZ - screenToWorldZ(mouseY);
        textureUpdateTimer = 10;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (keyCode == 256) {
            Minecraft.getInstance().setScreen(new SmartphoneScreen(true));
            return true;
        }
        return false;
    }

    @Override
    public void removed() {
        releaseMapTexture();
        super.removed();
    }
}
