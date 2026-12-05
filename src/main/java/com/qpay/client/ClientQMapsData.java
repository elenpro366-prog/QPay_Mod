
package com.qpay.client;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ClientQMapsData {

    private static final List<RoadView> roads = new ArrayList<>();
    private static final List<BlockPos> intersections = new ArrayList<>();
    private static final List<MapObjectView> mapObjects = new ArrayList<>();

    public static void set(
            List<RoadView> newRoads,
            List<BlockPos> newIntersections
    ) {
        set(newRoads, newIntersections, Collections.emptyList());
    }

    public static void set(
            List<RoadView> newRoads,
            List<BlockPos> newIntersections,
            List<MapObjectView> newObjects
    ) {
        roads.clear();
        intersections.clear();
        mapObjects.clear();

        if (newRoads != null) {
            roads.addAll(newRoads);
        }

        if (newIntersections != null) {
            for (BlockPos point : newIntersections) {
                intersections.add(point.immutable());
            }
        }

        if (newObjects != null) {
            mapObjects.addAll(newObjects);
        }
    }

    public static List<RoadView> getRoads() {
        return Collections.unmodifiableList(roads);
    }

    public static List<BlockPos> getIntersections() {
        return Collections.unmodifiableList(intersections);
    }

    public static List<MapObjectView> getMapObjects() {
        return Collections.unmodifiableList(mapObjects);
    }

    public static class RoadView {
        private final long id;
        private final String name;
        private final List<BlockPos> points;
        private final boolean oneWay;

        public RoadView(
                long id,
                String name,
                List<BlockPos> points,
                boolean oneWay
        ) {
            this.id = id;
            this.name = name;
            this.points = new ArrayList<>();

            for (BlockPos point : points) {
                this.points.add(point.immutable());
            }

            this.oneWay = oneWay;
        }

        public long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public List<BlockPos> getPoints() {
            return Collections.unmodifiableList(points);
        }

        public boolean isOneWay() {
            return oneWay;
        }
    }

    public static class MapObjectView {
        private final long id;
        private final String name;
        private final BlockPos position;

        public MapObjectView(
                long id,
                String name,
                BlockPos position
        ) {
            this.id = id;
            this.name = name;
            this.position = position.immutable();
        }

        public long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public BlockPos getPosition() {
            return position;
        }
    }
}
