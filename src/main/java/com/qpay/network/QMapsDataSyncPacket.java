
package com.qpay.network;

import com.qpay.client.ClientQMapsData;
import com.qpay.maps.QMapsSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class QMapsDataSyncPacket {

    private final List<ClientQMapsData.RoadView> roads;
    private final List<BlockPos> intersections;
    private final List<ClientQMapsData.MapObjectView> mapObjects;

    public QMapsDataSyncPacket(
            List<QMapsSavedData.Road> roads,
            List<BlockPos> intersections,
            List<QMapsSavedData.MapObject> mapObjects
    ) {
        this.roads = new ArrayList<>();

        for (QMapsSavedData.Road road : roads) {
            this.roads.add(new ClientQMapsData.RoadView(
                    road.getId(),
                    road.getName(),
                    road.getPoints(),
                    road.isOneWay()
            ));
        }

        this.intersections = new ArrayList<>();

        for (BlockPos point : intersections) {
            this.intersections.add(point.immutable());
        }

        this.mapObjects = new ArrayList<>();

        for (QMapsSavedData.MapObject object : mapObjects) {
            this.mapObjects.add(new ClientQMapsData.MapObjectView(
                    object.getId(),
                    object.getName(),
                    object.getPosition()
            ));
        }
    }

    private QMapsDataSyncPacket(
            List<ClientQMapsData.RoadView> roads,
            List<BlockPos> intersections,
            List<ClientQMapsData.MapObjectView> mapObjects,
            boolean clientData
    ) {
        this.roads = roads;
        this.intersections = intersections;
        this.mapObjects = mapObjects;
    }

    public static void encode(
            QMapsDataSyncPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeVarInt(packet.roads.size());

        for (ClientQMapsData.RoadView road : packet.roads) {
            buffer.writeLong(road.getId());
            buffer.writeUtf(road.getName(), 32);
            buffer.writeBoolean(road.isOneWay());
            buffer.writeVarInt(road.getPoints().size());

            for (BlockPos point : road.getPoints()) {
                buffer.writeBlockPos(point);
            }
        }

        buffer.writeVarInt(packet.intersections.size());

        for (BlockPos point : packet.intersections) {
            buffer.writeBlockPos(point);
        }

        buffer.writeVarInt(packet.mapObjects.size());

        for (ClientQMapsData.MapObjectView object : packet.mapObjects) {
            buffer.writeLong(object.getId());
            buffer.writeUtf(object.getName(), 48);
            buffer.writeBlockPos(object.getPosition());
        }
    }

    public static QMapsDataSyncPacket decode(FriendlyByteBuf buffer) {
        int roadCount = buffer.readVarInt();

        if (roadCount < 0 || roadCount > 10000) {
            throw new IllegalArgumentException("Invalid road count");
        }

        List<ClientQMapsData.RoadView> roads = new ArrayList<>();

        for (int i = 0; i < roadCount; i++) {
            long roadId = buffer.readLong();

            if (roadId <= 0L) {
                throw new IllegalArgumentException("Invalid road ID");
            }

            String name = buffer.readUtf(32);
            boolean oneWay = buffer.readBoolean();
            int pointCount = buffer.readVarInt();

            if (pointCount < 2 || pointCount > 12) {
                throw new IllegalArgumentException("Invalid road points");
            }

            List<BlockPos> points = new ArrayList<>();

            for (int j = 0; j < pointCount; j++) {
                points.add(buffer.readBlockPos());
            }

            roads.add(new ClientQMapsData.RoadView(
                    roadId,
                    name,
                    points,
                    oneWay
            ));
        }

        int intersectionCount = buffer.readVarInt();

        if (intersectionCount < 0 || intersectionCount > 10000) {
            throw new IllegalArgumentException("Invalid intersection count");
        }

        List<BlockPos> intersections = new ArrayList<>();

        for (int i = 0; i < intersectionCount; i++) {
            intersections.add(buffer.readBlockPos());
        }

        int objectCount = buffer.readVarInt();

        if (objectCount < 0 || objectCount > 10000) {
            throw new IllegalArgumentException("Invalid map object count");
        }

        List<ClientQMapsData.MapObjectView> objects = new ArrayList<>();

        for (int i = 0; i < objectCount; i++) {
            long id = buffer.readLong();
            String name = buffer.readUtf(48);
            BlockPos position = buffer.readBlockPos();

            if (id <= 0L || name.isBlank()) {
                throw new IllegalArgumentException("Invalid map object");
            }

            objects.add(new ClientQMapsData.MapObjectView(
                    id,
                    name,
                    position
            ));
        }

        return new QMapsDataSyncPacket(
                roads,
                intersections,
                objects,
                true
        );
    }

    public static void handle(
            QMapsDataSyncPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(
                        Dist.CLIENT,
                        () -> () -> ClientQMapsData.set(
                                packet.roads,
                                packet.intersections,
                                packet.mapObjects
                        )
                )
        );

        context.setPacketHandled(true);
    }
}
