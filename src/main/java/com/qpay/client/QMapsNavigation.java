
package com.qpay.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;

public final class QMapsNavigation {

    private static QMapsRoutePlanner.Route activeRoute;
    private static int currentPointIndex;

    private QMapsNavigation() {
    }

    public static boolean startRoute(double destinationX, double destinationZ) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null
                || minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            return false;
        }

        // Начальная точка всегда определяется по текущей позиции игрока.
        activeRoute = QMapsRoutePlanner.findRoute(
                ClientQMapsData.getRoads(),
                ClientQMapsData.getIntersections(),
                minecraft.player.getX(),
                minecraft.player.getZ(),
                destinationX,
                destinationZ
        );

        if (activeRoute == null || activeRoute.getPoints().size() < 2) {
            activeRoute = null;
            currentPointIndex = 0;
            return false;
        }

        currentPointIndex = 1;
        return true;
    }

    public static void clearRoute() {
        activeRoute = null;
        currentPointIndex = 0;
    }

    public static boolean hasRoute() {
        return activeRoute != null;
    }

    public static QMapsRoutePlanner.Route getRoute() {
        return activeRoute;
    }

    public static double getRemainingDistance() {
        if (activeRoute == null) {
            return 0.0;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null) {
            return 0.0;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        if (currentPointIndex >= points.size()) {
            return 0.0;
        }

        double distance = 0.0;
        double px = minecraft.player.getX();
        double pz = minecraft.player.getZ();

        QMapsRoutePlanner.RoutePoint next =
                points.get(currentPointIndex);

        distance += Math.hypot(
                next.getX() - px,
                next.getZ() - pz
        );

        for (int i = currentPointIndex + 1; i < points.size(); i++) {
            QMapsRoutePlanner.RoutePoint a = points.get(i - 1);
            QMapsRoutePlanner.RoutePoint b = points.get(i);

            distance += Math.hypot(
                    b.getX() - a.getX(),
                    b.getZ() - a.getZ()
            );
        }

        return distance;
    }

    public static QMapsRoutePlanner.RoutePoint getNextPoint() {
        if (activeRoute == null) {
            return null;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        if (currentPointIndex >= points.size()) {
            return null;
        }

        return points.get(currentPointIndex);
    }

    /**
     * Определяет название ближайшей дороги к следующей точке маршрута.
     */
    public static String getCurrentRoadName() {
        QMapsRoutePlanner.RoutePoint point = getNextPoint();

        if (point == null) {
            return "";
        }

        String nearestName = "";
        double nearestDistance = Double.POSITIVE_INFINITY;

        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<BlockPos> roadPoints = road.getPoints();

            for (int i = 1; i < roadPoints.size(); i++) {
                BlockPos first = roadPoints.get(i - 1);
                BlockPos second = roadPoints.get(i);

                double x1 = first.getX() + 0.5;
                double z1 = first.getZ() + 0.5;
                double x2 = second.getX() + 0.5;
                double z2 = second.getZ() + 0.5;

                double dx = x2 - x1;
                double dz = z2 - z1;

                double lengthSquared = dx * dx + dz * dz;

                if (lengthSquared < 0.0001) {
                    continue;
                }

                double t = (
                        (point.getX() - x1) * dx
                                + (point.getZ() - z1) * dz
                ) / lengthSquared;

                t = Math.max(0.0, Math.min(1.0, t));

                double projectedX = x1 + t * dx;
                double projectedZ = z1 + t * dz;

                double distance = Math.hypot(
                        point.getX() - projectedX,
                        point.getZ() - projectedZ
                );

                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearestName = road.getName();
                }
            }
        }

        return nearestName;
    }

    public static String getInstruction() {
        if (activeRoute == null) {
            return "";
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        if (currentPointIndex >= points.size()) {
            return "Продолжайте движение";
        }

        if (currentPointIndex + 1 >= points.size()) {
            return "Продолжайте до пункта назначения";
        }

        QMapsRoutePlanner.RoutePoint previous =
                points.get(currentPointIndex - 1);

        QMapsRoutePlanner.RoutePoint current =
                points.get(currentPointIndex);

        QMapsRoutePlanner.RoutePoint next =
                points.get(currentPointIndex + 1);

        double firstX = current.getX() - previous.getX();
        double firstZ = current.getZ() - previous.getZ();

        double secondX = next.getX() - current.getX();
        double secondZ = next.getZ() - current.getZ();

        double cross = firstX * secondZ - firstZ * secondX;
        double dot = firstX * secondX + firstZ * secondZ;

        if (Math.abs(cross) < 0.001
                || (dot > 0 && Math.abs(cross) < dot * 0.15)) {
            return "Двигайтесь прямо";
        }

        return cross > 0
                ? "Поверните направо"
                : "Поверните налево";
    }

    public static void clientTick() {
        if (activeRoute == null) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null
                || minecraft.level == null
                || minecraft.level.dimension() != Level.OVERWORLD) {
            clearRoute();
            return;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        QMapsRoutePlanner.RoutePoint destination =
                points.get(points.size() - 1);

        double destinationDistance = Math.hypot(
                minecraft.player.getX() - destination.getX(),
                minecraft.player.getZ() - destination.getZ()
        );

        // Автоматическое завершение в радиусе пяти блоков.
        if (destinationDistance <= 5.0) {
            clearRoute();
            return;
        }

        // Переходим к следующей точке, когда игрок приблизился к текущей.
        while (currentPointIndex < points.size() - 1) {
            QMapsRoutePlanner.RoutePoint point =
                    points.get(currentPointIndex);

            double distance = Math.hypot(
                    minecraft.player.getX() - point.getX(),
                    minecraft.player.getZ() - point.getZ()
            );

            if (distance > 3.0) {
                break;
            }

            currentPointIndex++;
        }
    }

    public static String getDistanceText() {
        double distance = getRemainingDistance();

        if (distance >= 1000.0) {
            return String.format("%.1f км", distance / 1000.0);
        }

        return Math.round(distance) + " м";
    }
}
