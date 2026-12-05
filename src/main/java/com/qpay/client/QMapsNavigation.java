
package com.qpay.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;

public final class QMapsNavigation {

    private static final double POINT_REACHED_DISTANCE = 3.0D;
    private static final double DESTINATION_REACHED_DISTANCE = 5.0D;
    private static final double TURN_ANGLE_THRESHOLD = 25.0D;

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

        QMapsRoutePlanner.Route route = QMapsRoutePlanner.findRoute(
                ClientQMapsData.getRoads(),
                ClientQMapsData.getIntersections(),
                minecraft.player.getX(),
                minecraft.player.getZ(),
                destinationX,
                destinationZ
        );

        if (route == null || route.getPoints().size() < 2) {
            clearRoute();
            return false;
        }

        activeRoute = route;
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

    public static int getCurrentPointIndex() {
        return currentPointIndex;
    }

    /**
     * Возвращает индекс ближайшего следующего поворота.
     * Промежуточные точки прямых участков пропускаются.
     * Если впереди нет поворотов, возвращается последняя точка маршрута.
     */
    public static int getNextManeuverIndex() {
        if (activeRoute == null) {
            return -1;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        int lastIndex = points.size() - 1;

        for (int i = Math.max(1, currentPointIndex);
             i < lastIndex;
             i++) {

            if (isTurnAt(points, i)) {
                return i;
            }
        }

        return lastIndex;
    }

    private static boolean isTurnAt(
            List<QMapsRoutePlanner.RoutePoint> points,
            int index
    ) {
        if (index <= 0 || index >= points.size() - 1) {
            return false;
        }

        QMapsRoutePlanner.RoutePoint previous = points.get(index - 1);
        QMapsRoutePlanner.RoutePoint current = points.get(index);
        QMapsRoutePlanner.RoutePoint next = points.get(index + 1);

        double firstX = current.getX() - previous.getX();
        double firstZ = current.getZ() - previous.getZ();

        double secondX = next.getX() - current.getX();
        double secondZ = next.getZ() - current.getZ();

        double firstLength = Math.hypot(firstX, firstZ);
        double secondLength = Math.hypot(secondX, secondZ);

        if (firstLength < 0.001D || secondLength < 0.001D) {
            return false;
        }

        double dot = firstX * secondX + firstZ * secondZ;

        double cosine = dot / (firstLength * secondLength);
        cosine = Math.max(-1.0D, Math.min(1.0D, cosine));

        double angle = Math.toDegrees(Math.acos(cosine));

        return angle >= TURN_ANGLE_THRESHOLD;
    }

    /**
     * Расстояние от игрока до следующего поворота.
     * Если поворотов больше нет, расстояние считается до назначения.
     */
    public static double getDistanceToNextManeuver() {
        if (activeRoute == null) {
            return 0.0D;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null) {
            return 0.0D;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        int maneuverIndex = getNextManeuverIndex();

        if (maneuverIndex < 0) {
            return 0.0D;
        }

        double distance = 0.0D;

        QMapsRoutePlanner.RoutePoint first =
                points.get(Math.min(currentPointIndex, maneuverIndex));

        distance += Math.hypot(
                first.getX() - minecraft.player.getX(),
                first.getZ() - minecraft.player.getZ()
        );

        for (int i = currentPointIndex + 1;
             i <= maneuverIndex;
             i++) {

            QMapsRoutePlanner.RoutePoint previous = points.get(i - 1);
            QMapsRoutePlanner.RoutePoint current = points.get(i);

            distance += Math.hypot(
                    current.getX() - previous.getX(),
                    current.getZ() - previous.getZ()
            );
        }

        return distance;
    }

    public static double getRemainingDistance() {
        if (activeRoute == null) {
            return 0.0D;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null) {
            return 0.0D;
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        QMapsRoutePlanner.RoutePoint first =
                points.get(Math.min(currentPointIndex, points.size() - 1));

        double distance = Math.hypot(
                first.getX() - minecraft.player.getX(),
                first.getZ() - minecraft.player.getZ()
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

    public static QMapsRoutePlanner.RoutePoint getNextManeuverPoint() {
        if (activeRoute == null) {
            return null;
        }

        int index = getNextManeuverIndex();

        if (index < 0) {
            return null;
        }

        return activeRoute.getPoints().get(index);
    }

    public static boolean hasUpcomingTurn() {
        if (activeRoute == null) {
            return false;
        }

        int index = getNextManeuverIndex();

        return index >= 0
                && index < activeRoute.getPoints().size() - 1;
    }

    public static String getCurrentRoadName() {
        QMapsRoutePlanner.RoutePoint point = getNextManeuverPoint();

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

                double x1 = first.getX() + 0.5D;
                double z1 = first.getZ() + 0.5D;
                double x2 = second.getX() + 0.5D;
                double z2 = second.getZ() + 0.5D;

                double dx = x2 - x1;
                double dz = z2 - z1;

                double lengthSquared = dx * dx + dz * dz;

                if (lengthSquared < 0.0001D) {
                    continue;
                }

                double t = (
                        (point.getX() - x1) * dx
                                + (point.getZ() - z1) * dz
                ) / lengthSquared;

                t = Math.max(0.0D, Math.min(1.0D, t));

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

        if (!hasUpcomingTurn()) {
            return "Продолжайте до пункта назначения";
        }

        List<QMapsRoutePlanner.RoutePoint> points =
                activeRoute.getPoints();

        int index = getNextManeuverIndex();

        QMapsRoutePlanner.RoutePoint previous = points.get(index - 1);
        QMapsRoutePlanner.RoutePoint current = points.get(index);
        QMapsRoutePlanner.RoutePoint next = points.get(index + 1);

        double firstX = current.getX() - previous.getX();
        double firstZ = current.getZ() - previous.getZ();

        double secondX = next.getX() - current.getX();
        double secondZ = next.getZ() - current.getZ();

        double cross = firstX * secondZ - firstZ * secondX;

        if (cross > 0.0D) {
            return "Поверните направо";
        }

        return "Поверните налево";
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

        if (destinationDistance <= DESTINATION_REACHED_DISTANCE) {
            clearRoute();
            return;
        }

        while (currentPointIndex < points.size() - 1) {
            QMapsRoutePlanner.RoutePoint point =
                    points.get(currentPointIndex);

            double distance = Math.hypot(
                    minecraft.player.getX() - point.getX(),
                    minecraft.player.getZ() - point.getZ()
            );

            if (distance > POINT_REACHED_DISTANCE) {
                break;
            }

            currentPointIndex++;
        }
    }

    public static String getDistanceText() {
        double distance = getDistanceToNextManeuver();

        if (distance >= 1000.0D) {
            return String.format("%.1f км", distance / 1000.0D);
        }

        return Math.round(distance) + " м";
    }

    public static String getDestinationDistanceText() {
        double distance = getRemainingDistance();

        if (distance >= 1000.0D) {
            return String.format("%.1f км", distance / 1000.0D);
        }

        return Math.round(distance) + " м";
    }
}
