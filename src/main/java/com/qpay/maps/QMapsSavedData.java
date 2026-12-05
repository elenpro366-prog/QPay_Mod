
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
    private final List<MapObject> objects = new ArrayList<>();

    private long nextRoadId = 1L;
    private long nextObjectId = 1L;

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
        long highestRoadId = 0L;

        for (int i = 0; i < roadsTag.size(); i++) {
            CompoundTag roadTag = roadsTag.getCompound(i);

            String name = roadTag.getString("Name");
            boolean oneWay = roadTag.getBoolean("OneWay");
            UUID owner = readUuid(roadTag.getString("Owner"));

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

            if (points.size() >= 2 && points.size() <= 12) {
                long roadId = roadTag.getLong("RoadId");

                if (roadId <= 0L || containsRoadId(data.roads, roadId)) {
                    roadId = highestRoadId + 1L;
                }

                highestRoadId = Math.max(highestRoadId, roadId);

                data.roads.add(new Road(
                        roadId,
                        name,
                        points,
                        oneWay,
                        owner
                ));
            }
        }

        data.nextRoadId = Math.max(
                1L,
                Math.max(tag.getLong("NextRoadId"), highestRoadId + 1L)
        );

        ListTag intersectionsTag =
                tag.getList("Intersections", Tag.TAG_COMPOUND);

        for (int i = 0; i < intersectionsTag.size(); i++) {
            CompoundTag pointTag = intersectionsTag.getCompound(i);

            BlockPos position = new BlockPos(
                    pointTag.getInt("X"),
                    pointTag.getInt("Y"),
                    pointTag.getInt("Z")
            );

            if (!data.intersections.contains(position)) {
                data.intersections.add(position);
            }
        }

        ListTag objectsTag = tag.getList("MapObjects", Tag.TAG_COMPOUND);
        long highestObjectId = 0L;

        for (int i = 0; i < objectsTag.size(); i++) {
            CompoundTag objectTag = objectsTag.getCompound(i);

            long objectId = objectTag.getLong("ObjectId");

            if (objectId <= 0L || containsObjectId(data.objects, objectId)) {
                objectId = highestObjectId + 1L;
            }

            highestObjectId = Math.max(highestObjectId, objectId);

            String name = objectTag.getString("Name");
            if (name.isBlank()) {
                continue;
            }

            BlockPos position = new BlockPos(
                    objectTag.getInt("X"),
                    objectTag.getInt("Y"),
                    objectTag.getInt("Z")
            );

            data.objects.add(new MapObject(
                    objectId,
                    name,
                    position,
                    readUuid(objectTag.getString("Owner"))
            ));
        }

        data.nextObjectId = Math.max(
                1L,
                Math.max(tag.getLong("NextObjectId"), highestObjectId + 1L)
        );

        return data;
    }

    private static UUID readUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (Exception exception) {
            return new UUID(0L, 0L);
        }
    }

    private static boolean containsRoadId(List<Road> roads, long id) {
        for (Road road : roads) {
            if (road.getId() == id) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsObjectId(
            List<MapObject> objects,
            long id
    ) {
        for (MapObject object : objects) {
            if (object.getId() == id) {
                return true;
            }
        }
        return false;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag roadsTag = new ListTag();

        for (Road road : roads) {
            CompoundTag roadTag = new CompoundTag();

            roadTag.putLong("RoadId", road.getId());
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
        tag.putLong("NextRoadId", nextRoadId);

        ListTag intersectionsTag = new ListTag();

        for (BlockPos point : intersections) {
            CompoundTag pointTag = new CompoundTag();
            pointTag.putInt("X", point.getX());
            pointTag.putInt("Y", point.getY());
            pointTag.putInt("Z", point.getZ());
            intersectionsTag.add(pointTag);
        }

        tag.put("Intersections", intersectionsTag);

        ListTag objectsTag = new ListTag();

        for (MapObject object : objects) {
            CompoundTag objectTag = new CompoundTag();

            objectTag.putLong("ObjectId", object.getId());
            objectTag.putString("Name", object.getName());
            objectTag.putInt("X", object.getPosition().getX());
            objectTag.putInt("Y", object.getPosition().getY());
            objectTag.putInt("Z", object.getPosition().getZ());
            objectTag.putString("Owner", object.getOwner().toString());

            objectsTag.add(objectTag);
        }

        tag.put("MapObjects", objectsTag);
        tag.putLong("NextObjectId", nextObjectId);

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
                || points.size() > 12
                || owner == null
                || nextRoadId <= 0L
                || nextRoadId == Long.MAX_VALUE) {
            return null;
        }

        Road road = new Road(
                nextRoadId++,
                name.trim(),
                points,
                oneWay,
                owner
        );

        roads.add(road);
        setDirty();
        return road;
    }

    public boolean removeRoad(long roadId) {
        if (roadId <= 0L) {
            return false;
        }

        boolean removed = roads.removeIf(road -> road.getId() == roadId);

        if (removed) {
            setDirty();
        }

        return removed;
    }

    public boolean addIntersection(BlockPos position) {
        if (position == null || intersections.contains(position)) {
            return false;
        }

        intersections.add(position.immutable());
        setDirty();
        return true;
    }

    public boolean removeIntersection(BlockPos position) {
        if (position == null) {
            return false;
        }

        boolean removed = intersections.removeIf(position::equals);

        if (removed) {
            setDirty();
        }

        return removed;
    }

    public MapObject addMapObject(
            String name,
            BlockPos position,
            UUID owner
    ) {
        if (name == null || name.trim().isEmpty()
                || name.trim().length() > 48
                || position == null
                || owner == null
                || nextObjectId <= 0L
                || nextObjectId == Long.MAX_VALUE) {
            return null;
        }

        MapObject object = new MapObject(
                nextObjectId++,
                name.trim(),
                position,
                owner
        );

        objects.add(object);
        setDirty();
        return object;
    }

    public boolean removeMapObject(long objectId) {
        if (objectId <= 0L) {
            return false;
        }

        boolean removed = objects.removeIf(
                object -> object.getId() == objectId
        );

        if (removed) {
            setDirty();
        }

        return removed;
    }

    public List<Road> getRoads() {
        return Collections.unmodifiableList(roads);
    }

    public List<BlockPos> getIntersections() {
        return Collections.unmodifiableList(intersections);
    }

    public List<MapObject> getMapObjects() {
        return Collections.unmodifiableList(objects);
    }

    public static class Road {
        private final long id;
        private final String name;
        private final List<BlockPos> points;
        private final boolean oneWay;
        private final UUID owner;

        public Road(
                long id,
                String name,
                List<BlockPos> points,
                boolean oneWay,
                UUID owner
        ) {
            this.id = id;
            this.name = name;
            this.points = new ArrayList<>();

            for (BlockPos point : points) {
                this.points.add(point.immutable());
            }

            this.oneWay = oneWay;
            this.owner = owner;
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

        public UUID getOwner() {
            return owner;
        }
    }

    public static class MapObject {
        private final long id;
        private final String name;
        private final BlockPos position;
        private final UUID owner;

        public MapObject(
                long id,
                String name,
                BlockPos position,
                UUID owner
        ) {
            this.id = id;
            this.name = name;
            this.position = position.immutable();
            this.owner = owner;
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

        public UUID getOwner() {
            return owner;
        }
    }
}
