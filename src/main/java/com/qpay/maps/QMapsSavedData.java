
package com.qpay.maps;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class QMapsSavedData extends SavedData {

    private static final String DATA_NAME = "qmaps_data";

    private final List<Road> roads = new ArrayList<>();
    private final List<BlockPos> intersections = new ArrayList<>();

    public static QMapsSavedData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();

        return overworld.getDataStorage().computeIfAbsent(
                QMapsSavedData::load,
                QMapsSavedData::new,
                DATA_NAME
        );
    }

    public static QMapsSavedData load(CompoundTag tag) {
        QMapsSavedData data = new QMapsSavedData();

        ListTag roadsTag = tag.getList("Roads", Tag.TAG_COMPOUND);

        for (int i = 0; i < roadsTag.size(); i++) {
            CompoundTag roadTag = roadsTag.getCompound(i);

            String name = roadTag.getString("Name");
            boolean oneWay = roadTag.getBoolean("OneWay");
            String ownerString = roadTag.getString("Owner");

            UUID owner;

            try {
                owner = UUID.fromString(ownerString);
            } catch (Exception exception) {
                owner = new UUID(0L, 0L);
            }

            List<BlockPos> points = new ArrayList<>();
            ListTag pointsTag = roadTag.getList("Points", Tag.TAG_COMPOUND);

            for (int j = 0; j < pointsTag.size(); j++) {
                CompoundTag pointTag = pointsTag.getCompound(j);

                points.add(new BlockPos(
                        pointTag.getInt("X"),
                        pointTag.getInt("Y"),
                        pointTag.getInt("Z")
                ));
            }

            if (points.size() >= 2) {
                data.roads.add(new Road(
                        name,
                        points,
                        oneWay,
                        owner
                ));
            }
        }

        ListTag intersectionsTag =
                tag.getList("Intersections", Tag.TAG_COMPOUND);

        for (int i = 0; i < intersectionsTag.size(); i++) {
            CompoundTag pointTag = intersectionsTag.getCompound(i);

            data.intersections.add(new BlockPos(
                    pointTag.getInt("X"),
                    pointTag.getInt("Y"),
                    pointTag.getInt("Z")
            ));
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag roadsTag = new ListTag();

        for (Road road : roads) {
            CompoundTag roadTag = new CompoundTag();

            roadTag.putString("Name", road.getName());
            roadTag.putBoolean("OneWay", road.isOneWay());
            roadTag.putString("Owner", road.getOwner().toString());

            ListTag pointsTag = new ListTag();

            for (BlockPos point : road.getPoints()) {
                CompoundTag pointTag = new CompoundTag();

                pointTag.putInt("X", point.getX());
                pointTag.putInt("Y", point.getY());
                pointTag.putInt("Z", point.getZ());

                pointsTag.add(pointTag);
            }

            roadTag.put("Points", pointsTag);
            roadsTag.add(roadTag);
        }

        tag.put("Roads", roadsTag);

        ListTag intersectionsTag = new ListTag();

        for (BlockPos point : intersections) {
            CompoundTag pointTag = new CompoundTag();

            pointTag.putInt("X", point.getX());
            pointTag.putInt("Y", point.getY());
            pointTag.putInt("Z", point.getZ());

            intersectionsTag.add(pointTag);
        }

        tag.put("Intersections", intersectionsTag);

        return tag;
    }

    public Road addRoad(
            String name,
            List<BlockPos> points,
            boolean oneWay,
            UUID owner
    ) {
        if (name == null || name.trim().isEmpty()
                || points == null || points.size() < 2
                || points.size() > 12) {
            return null;
        }

        Road road = new Road(
                name.trim(),
                points,
                oneWay,
                owner
        );

        roads.add(road);
        setDirty();

        return road;
    }

    public boolean addIntersection(BlockPos position) {
        for (BlockPos existing : intersections) {
            if (existing.equals(position)) {
                return false;
            }
        }

        intersections.add(position.immutable());
        setDirty();

        return true;
    }

    public List<Road> getRoads() {
        return Collections.unmodifiableList(roads);
    }

    public List<BlockPos> getIntersections() {
        return Collections.unmodifiableList(intersections);
    }

    public static class Road {

        private final String name;
        private final List<BlockPos> points;
        private final boolean oneWay;
        private final UUID owner;

        public Road(
                String name,
                List<BlockPos> points,
                boolean oneWay,
                UUID owner
        ) {
            this.name = name;
            this.points = new ArrayList<>();

            for (BlockPos point : points) {
                this.points.add(point.immutable());
            }

            this.oneWay = oneWay;
            this.owner = owner;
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

        public UUID getOwner() {
            return owner;
        }
    }
}
