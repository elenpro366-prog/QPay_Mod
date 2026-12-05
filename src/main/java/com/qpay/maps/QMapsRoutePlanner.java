
package com.qpay.maps;

import com.qpay.client.ClientQMapsData;
import net.minecraft.core.BlockPos;

import java.util.*;

public final class QMapsRoutePlanner {

    private static final double MAX_SNAP_DISTANCE = 64.0;
    private static final double INTERSECTION_RADIUS = 4.0;

    private QMapsRoutePlanner() {
    }

    public static Route findRoute(
            double startX,
            double startZ,
            double destinationX,
            double destinationZ
    ) {
        List<Segment> segments = new ArrayList<>();

        for (ClientQMapsData.RoadView road : ClientQMapsData.getRoads()) {
            List<BlockPos> points = road.getPoints();

            for (int i = 1; i < points.size(); i++) {
                BlockPos a = points.get(i - 1);
                BlockPos b = points.get(i);

                if (a.getX() == b.getX() && a.getZ() == b.getZ()) {
                    continue;
                }

                Segment segment = new Segment(
                        a.getX() + 0.5,
                        a.getZ() + 0.5,
                        b.getX() + 0.5,
                        b.getZ() + 0.5,
                        road.getName(),
                        road.isOneWay()
                );

                segments.add(segment);
            }
        }

        if (segments.isEmpty()) {
            return null;
        }

        // Разрезаем дороги в местах явно отмеченных перекрёстков.
        for (BlockPos intersection : ClientQMapsData.getIntersections()) {
            double ix = intersection.getX() + 0.5;
            double iz = intersection.getZ() + 0.5;

            for (Segment segment : segments) {
                Projection projection = project(
                        ix, iz,
                        segment.ax, segment.az,
                        segment.bx, segment.bz
                );

                if (projection.distance <= INTERSECTION_RADIUS
                        && projection.t > 0.001
                        && projection.t < 0.999) {
                    segment.addSplit(projection.t);
                }
            }
        }

        Segment startSegment = findNearestSegment(
                segments, startX, startZ
        );

        Segment destinationSegment = findNearestSegment(
                segments, destinationX, destinationZ
        );

        if (startSegment == null || destinationSegment == null) {
            return null;
        }

        Projection startProjection = project(
                startX, startZ,
                startSegment.ax, startSegment.az,
                startSegment.bx, startSegment.bz
        );

        Projection destinationProjection = project(
                destinationX, destinationZ,
                destinationSegment.ax, destinationSegment.az,
                destinationSegment.bx, destinationSegment.bz
        );

        if (startProjection.distance > MAX_SNAP_DISTANCE
                || destinationProjection.distance > MAX_SNAP_DISTANCE) {
            return null;
        }

        startSegment.addSplit(startProjection.t);
        destinationSegment.addSplit(destinationProjection.t);

        Map<String, Node> nodes = new HashMap<>();

        for (Segment segment : segments) {
            segment.buildEdges(nodes);
        }

        Node start = getNode(
                nodes,
                startProjection.x,
                startProjection.z
        );

        Node destination = getNode(
                nodes,
                destinationProjection.x,
                destinationProjection.z
        );

        if (start == null || destination == null) {
            return null;
        }

        return dijkstra(start, destination);
    }

    private static Segment findNearestSegment(
            List<Segment> segments,
            double x,
            double z
    ) {
        Segment nearest = null;
        double bestDistance = Double.MAX_VALUE;

        for (Segment segment : segments) {
            Projection projection = project(
                    x, z,
                    segment.ax, segment.az,
                    segment.bx, segment.bz
            );

            if (projection.distance < bestDistance) {
                bestDistance = projection.distance;
                nearest = segment;
            }
        }

        return nearest;
    }

    private static Projection project(
            double px,
            double pz,
            double ax,
            double az,
            double bx,
            double bz
    ) {
        double dx = bx - ax;
        double dz = bz - az;
        double lengthSquared = dx * dx + dz * dz;

        double t = lengthSquared <= 0.000001
                ? 0.0
                : ((px - ax) * dx + (pz - az) * dz)
                / lengthSquared;

        t = Math.max(0.0, Math.min(1.0, t));

        double x = ax + t * dx;
        double z = az + t * dz;

        return new Projection(
                t,
                x,
                z,
                Math.hypot(px - x, pz - z)
        );
    }

    private static Node getNode(
            Map<String, Node> nodes,
            double x,
            double z
    ) {
        return nodes.get(key(x, z));
    }

    private static String key(double x, double z) {
        return Math.round(x * 1000.0)
                + ":"
                + Math.round(z * 1000.0);
    }

    private static Node getOrCreateNode(
            Map<String, Node> nodes,
            double x,
            double z
    ) {
        String key = key(x, z);

        return nodes.computeIfAbsent(
                key,
                ignored -> new Node(x, z)
        );
    }

    private static Route dijkstra(Node start, Node destination) {
        Map<Node, Double> distances = new HashMap<>();
        Map<Node, Edge> previous = new HashMap<>();

        PriorityQueue<NodeDistance> queue =
                new PriorityQueue<>(
                        Comparator.comparingDouble(value -> value.distance)
                );

        distances.put(start, 0.0);
        queue.add(new NodeDistance(start, 0.0));

        while (!queue.isEmpty()) {
            NodeDistance current = queue.poll();

            if (current.distance > distances.getOrDefault(
                    current.node, Double.MAX_VALUE
            )) {
                continue;
            }

            if (current.node == destination) {
                break;
            }

            for (Edge edge : current.node.edges) {
                double newDistance =
                        current.distance + edge.distance;

                if (newDistance < distances.getOrDefault(
                        edge.to, Double.MAX_VALUE
                )) {
                    distances.put(edge.to, newDistance);
                    previous.put(edge.to, edge);

                    queue.add(new NodeDistance(
                            edge.to,
                            newDistance
                    ));
                }
            }
        }

        if (!distances.containsKey(destination)) {
            return null;
        }

        List<Edge> reversed = new ArrayList<>();
        Node current = destination;

        while (current != start) {
            Edge edge = previous.get(current);

            if (edge == null) {
                return null;
            }

            reversed.add(edge);
            current = edge.from;
        }

        Collections.reverse(reversed);

        List<RoutePoint> routePoints = new ArrayList<>();

        routePoints.add(new RoutePoint(
                start.x,
                start.z,
                reversed.isEmpty() ? "" : reversed.get(0).roadName
        ));

        for (Edge edge : reversed) {
            routePoints.add(new RoutePoint(
                    edge.to.x,
                    edge.to.z,
                    edge.roadName
            ));
        }

        return new Route(
                routePoints,
                distances.get(destination)
        );
    }

    private static class Segment {
        final double ax;
        final double az;
        final double bx;
        final double bz;
        final String roadName;
        final boolean oneWay;
        final TreeSet<Double> splits = new TreeSet<>();

        Segment(
                double ax,
                double az,
                double bx,
                double bz,
                String roadName,
                boolean oneWay
        ) {
            this.ax = ax;
            this.az = az;
            this.bx = bx;
            this.bz = bz;
            this.roadName = roadName == null
                    ? "Без названия"
                    : roadName;
            this.oneWay = oneWay;

            splits.add(0.0);
            splits.add(1.0);
        }

        void addSplit(double t) {
            splits.add(Math.max(0.0, Math.min(1.0, t)));
        }

        void buildEdges(Map<String, Node> nodes) {
            List<Double> values = new ArrayList<>(splits);

            for (int i = 1; i < values.size(); i++) {
                double firstT = values.get(i - 1);
                double secondT = values.get(i);

                Node first = getOrCreateNode(
                        nodes,
                        ax + (bx - ax) * firstT,
                        az + (bz - az) * firstT
                );

                Node second = getOrCreateNode(
                        nodes,
                        ax + (bx - ax) * secondT,
                        az + (bz - az) * secondT
                );

                double distance = Math.hypot(
                        second.x - first.x,
                        second.z - first.z
                );

                if (distance <= 0.0001) {
                    continue;
                }

                first.edges.add(new Edge(
                        first, second, distance, roadName
                ));

                if (!oneWay) {
                    second.edges.add(new Edge(
                            second, first, distance, roadName
                    ));
                }
            }
        }
    }

    private static class Projection {
        final double t;
        final double x;
        final double z;
        final double distance;

        Projection(double t, double x, double z, double distance) {
            this.t = t;
            this.x = x;
            this.z = z;
            this.distance = distance;
        }
    }

    private static class Node {
        final double x;
        final double z;
        final List<Edge> edges = new ArrayList<>();

        Node(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    private static class Edge {
        final Node from;
        final Node to;
        final double distance;
        final String roadName;

        Edge(Node from, Node to, double distance, String roadName) {
            this.from = from;
            this.to = to;
            this.distance = distance;
            this.roadName = roadName;
        }
    }

    private static class NodeDistance {
        final Node node;
        final double distance;

        NodeDistance(Node node, double distance) {
            this.node = node;
            this.distance = distance;
        }
    }

    public static class Route {
        private final List<RoutePoint> points;
        private final double distance;

        Route(List<RoutePoint> points, double distance) {
            this.points = Collections.unmodifiableList(
                    new ArrayList<>(points)
            );
            this.distance = distance;
        }

        public List<RoutePoint> getPoints() {
            return points;
        }

        public double getDistance() {
            return distance;
        }
    }

    public static class RoutePoint {
        private final double x;
        private final double z;
        private final String roadName;

        RoutePoint(double x, double z, String roadName) {
            this.x = x;
            this.z = z;
            this.roadName = roadName;
        }

        public double getX() {
            return x;
        }

        public double getZ() {
            return z;
        }

        public String getRoadName() {
            return roadName;
        }
    }
}
