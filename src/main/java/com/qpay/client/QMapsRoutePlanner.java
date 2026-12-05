package com.qpay.client;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

public final class QMapsRoutePlanner {

    private static final double MAX_SNAP_DISTANCE = 64.0;
    private static final double INTERSECTION_TOLERANCE = 4.0;
    private static final double EPSILON = 0.0001;

    private QMapsRoutePlanner() {
    }

    public static Route findRoute(
            List<ClientQMapsData.RoadView> roads,
            List<BlockPos> intersections,
            double startX,
            double startZ,
            double endX,
            double endZ
    ) {
        if (roads == null || roads.isEmpty()) {
            return null;
        }

        Snap startSnap = findNearestSegment(
                roads,
                startX,
                startZ
        );

        Snap endSnap = findNearestSegment(
                roads,
                endX,
                endZ
        );

        if (startSnap == null || endSnap == null
                || startSnap.distance > MAX_SNAP_DISTANCE
                || endSnap.distance > MAX_SNAP_DISTANCE) {
            return null;
        }

        Graph graph = new Graph();

        for (int roadIndex = 0; roadIndex < roads.size(); roadIndex++) {
            ClientQMapsData.RoadView road = roads.get(roadIndex);
            List<BlockPos> points = road.getPoints();

            for (int segmentIndex = 1;
                 segmentIndex < points.size();
                 segmentIndex++) {

                BlockPos first = points.get(segmentIndex - 1);
                BlockPos second = points.get(segmentIndex);

                double x1 = first.getX() + 0.5;
                double z1 = first.getZ() + 0.5;
                double x2 = second.getX() + 0.5;
                double z2 = second.getZ() + 0.5;

                List<BreakPoint> breaks = new ArrayList<>();

                breaks.add(new BreakPoint(0.0, x1, z1));
                breaks.add(new BreakPoint(1.0, x2, z2));

                addIntersectionBreaks(
                        breaks,
                        intersections,
                        x1,
                        z1,
                        x2,
                        z2
                );

                if (startSnap.roadIndex == roadIndex
                        && startSnap.segmentIndex == segmentIndex) {
                    breaks.add(new BreakPoint(
                            startSnap.t,
                            startSnap.x,
                            startSnap.z
                    ));
                }

                if (endSnap.roadIndex == roadIndex
                        && endSnap.segmentIndex == segmentIndex) {
                    breaks.add(new BreakPoint(
                            endSnap.t,
                            endSnap.x,
                            endSnap.z
                    ));
                }

                breaks.sort(Comparator.comparingDouble(
                        point -> point.t
                ));

                List<BreakPoint> uniqueBreaks = new ArrayList<>();

                for (BreakPoint point : breaks) {
                    if (uniqueBreaks.isEmpty()
                            || Math.abs(
                            point.t
                                    - uniqueBreaks.get(
                                    uniqueBreaks.size() - 1
                            ).t
                    ) > EPSILON) {
                        uniqueBreaks.add(point);
                    }
                }

                for (int i = 1; i < uniqueBreaks.size(); i++) {
                    BreakPoint a = uniqueBreaks.get(i - 1);
                    BreakPoint b = uniqueBreaks.get(i);

                    GraphNode from = graph.getNode(a.x, a.z);
                    GraphNode to = graph.getNode(b.x, b.z);

                    double distance = Math.hypot(
                            b.x - a.x,
                            b.z - a.z
                    );

                    if (distance <= EPSILON || from == to) {
                        continue;
                    }

                    graph.addEdge(from, to, distance);

                    if (!road.isOneWay()) {
                        graph.addEdge(to, from, distance);
                    }
                }
            }
        }

        GraphNode startNode = graph.getNodeIfExists(
                startSnap.x,
                startSnap.z
        );

        GraphNode endNode = graph.getNodeIfExists(
                endSnap.x,
                endSnap.z
        );

        if (startNode == null || endNode == null) {
            return null;
        }

        List<GraphNode> graphPath = findShortestPath(
                graph.nodes,
                startNode,
                endNode
        );

        if (graphPath.isEmpty()) {
            return null;
        }

        List<RoutePoint> result = new ArrayList<>();

        addRoutePoint(result, startX, startZ);
        addRoutePoint(result, startSnap.x, startSnap.z);

        for (GraphNode node : graphPath) {
            addRoutePoint(result, node.x, node.z);
        }

        addRoutePoint(result, endSnap.x, endSnap.z);
        addRoutePoint(result, endX, endZ);

        double distance = 0.0;

        for (int i = 1; i < result.size(); i++) {
            RoutePoint a = result.get(i - 1);
            RoutePoint b = result.get(i);

            distance += Math.hypot(
                    b.x - a.x,
                    b.z - a.z
            );
        }

        return new Route(result, distance);
    }

    private static void addIntersectionBreaks(
            List<BreakPoint> breaks,
            List<BlockPos> intersections,
            double x1,
            double z1,
            double x2,
            double z2
    ) {
        if (intersections == null || intersections.isEmpty()) {
            return;
        }

        double dx = x2 - x1;
        double dz = z2 - z1;
        double lengthSquared = dx * dx + dz * dz;

        if (lengthSquared <= EPSILON) {
            return;
        }

        for (BlockPos intersection : intersections) {
            double ix = intersection.getX() + 0.5;
            double iz = intersection.getZ() + 0.5;

            double t = (
                    (ix - x1) * dx
                            + (iz - z1) * dz
            ) / lengthSquared;

            if (t <= EPSILON || t >= 1.0 - EPSILON) {
                continue;
            }

            double projectedX = x1 + t * dx;
            double projectedZ = z1 + t * dz;

            double distance = Math.hypot(
                    ix - projectedX,
                    iz - projectedZ
            );

            if (distance <= INTERSECTION_TOLERANCE) {
                breaks.add(new BreakPoint(t, ix, iz));
            }
        }
    }

    private static Snap findNearestSegment(
            List<ClientQMapsData.RoadView> roads,
            double x,
            double z
    ) {
        Snap nearest = null;

        for (int roadIndex = 0;
             roadIndex < roads.size();
             roadIndex++) {

            List<BlockPos> points =
                    roads.get(roadIndex).getPoints();

            for (int segmentIndex = 1;
                 segmentIndex < points.size();
                 segmentIndex++) {

                BlockPos first = points.get(segmentIndex - 1);
                BlockPos second = points.get(segmentIndex);

                double x1 = first.getX() + 0.5;
                double z1 = first.getZ() + 0.5;
                double x2 = second.getX() + 0.5;
                double z2 = second.getZ() + 0.5;

                double dx = x2 - x1;
                double dz = z2 - z1;

                double lengthSquared = dx * dx + dz * dz;

                if (lengthSquared <= EPSILON) {
                    continue;
                }

                double t = (
                        (x - x1) * dx
                                + (z - z1) * dz
                ) / lengthSquared;

                t = Math.max(0.0, Math.min(1.0, t));

                double projectedX = x1 + t * dx;
                double projectedZ = z1 + t * dz;

                double distance = Math.hypot(
                        x - projectedX,
                        z - projectedZ
                );

                if (nearest == null || distance < nearest.distance) {
                    nearest = new Snap(
                            roadIndex,
                            segmentIndex,
                            t,
                            projectedX,
                            projectedZ,
                            distance
                    );
                }
            }
        }

        return nearest;
    }

    private static List<GraphNode> findShortestPath(
            List<GraphNode> nodes,
            GraphNode start,
            GraphNode end
    ) {
        Map<GraphNode, Double> distances = new HashMap<>();
        Map<GraphNode, GraphNode> previous = new HashMap<>();

        PriorityQueue<NodeState> queue = new PriorityQueue<>(
                Comparator.comparingDouble(state -> state.distance)
        );

        for (GraphNode node : nodes) {
            distances.put(node, Double.POSITIVE_INFINITY);
        }

        distances.put(start, 0.0);
        queue.add(new NodeState(start, 0.0));

        while (!queue.isEmpty()) {
            NodeState current = queue.poll();

            double knownDistance = distances.getOrDefault(
                    current.node,
                    Double.POSITIVE_INFINITY
            );

            if (current.distance > knownDistance) {
                continue;
            }

            if (current.node == end) {
                break;
            }

            for (Edge edge : current.node.edges) {
                double newDistance =
                        current.distance + edge.distance;

                double oldDistance = distances.getOrDefault(
                        edge.to,
                        Double.POSITIVE_INFINITY
                );

                if (newDistance < oldDistance) {
                    distances.put(edge.to, newDistance);
                    previous.put(edge.to, current.node);

                    queue.add(new NodeState(
                            edge.to,
                            newDistance
                    ));
                }
            }
        }

        if (!distances.containsKey(end)
                || !Double.isFinite(distances.get(end))) {
            return Collections.emptyList();
        }

        List<GraphNode> path = new ArrayList<>();
        GraphNode current = end;

        while (current != null) {
            path.add(current);

            if (current == start) {
                break;
            }

            current = previous.get(current);
        }

        if (path.isEmpty() || path.get(path.size() - 1) != start) {
            return Collections.emptyList();
        }

        Collections.reverse(path);
        return path;
    }

    private static void addRoutePoint(
            List<RoutePoint> points,
            double x,
            double z
    ) {
        if (!points.isEmpty()) {
            RoutePoint previous = points.get(points.size() - 1);

            if (Math.hypot(previous.x - x, previous.z - z) < 0.01) {
                return;
            }
        }

        points.add(new RoutePoint(x, z));
    }

    private static String nodeKey(double x, double z) {
        return Math.round(x * 1000.0)
                + ":"
                + Math.round(z * 1000.0);
    }

    private static class Graph {

        private final List<GraphNode> nodes = new ArrayList<>();
        private final Map<String, GraphNode> nodeMap = new HashMap<>();

        private GraphNode getNode(double x, double z) {
            String key = nodeKey(x, z);

            GraphNode existing = nodeMap.get(key);

            if (existing != null) {
                return existing;
            }

            GraphNode node = new GraphNode(x, z);

            nodeMap.put(key, node);
            nodes.add(node);

            return node;
        }

        private GraphNode getNodeIfExists(double x, double z) {
            return nodeMap.get(nodeKey(x, z));
        }

        private void addEdge(
                GraphNode from,
                GraphNode to,
                double distance
        ) {
            from.edges.add(new Edge(to, distance));
        }
    }

    private static class GraphNode {

        private final double x;
        private final double z;
        private final List<Edge> edges = new ArrayList<>();

        private GraphNode(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    private static class Edge {

        private final GraphNode to;
        private final double distance;

        private Edge(GraphNode to, double distance) {
            this.to = to;
            this.distance = distance;
        }
    }

    private static class NodeState {

        private final GraphNode node;
        private final double distance;

        private NodeState(GraphNode node, double distance) {
            this.node = node;
            this.distance = distance;
        }
    }

    private static class BreakPoint {

        private final double t;
        private final double x;
        private final double z;

        private BreakPoint(double t, double x, double z) {
            this.t = t;
            this.x = x;
            this.z = z;
        }
    }

    private static class Snap {

        private final int roadIndex;
        private final int segmentIndex;
        private final double t;
        private final double x;
        private final double z;
        private final double distance;

        private Snap(
                int roadIndex,
                int segmentIndex,
                double t,
                double x,
                double z,
                double distance
        ) {
            this.roadIndex = roadIndex;
            this.segmentIndex = segmentIndex;
            this.t = t;
            this.x = x;
            this.z = z;
            this.distance = distance;
        }
    }

    public static class RoutePoint {

        private final double x;
        private final double z;

        public RoutePoint(double x, double z) {
            this.x = x;
            this.z = z;
        }

        public double getX() {
            return x;
        }

        public double getZ() {
            return z;
        }
    }

    public static class Route {

        private final List<RoutePoint> points;
        private final double distance;

        private Route(List<RoutePoint> points, double distance) {
            this.points = new ArrayList<>(points);
            this.distance = distance;
        }

        public List<RoutePoint> getPoints() {
            return Collections.unmodifiableList(points);
        }

        public double getDistance() {
            return distance;
        }
    }
}