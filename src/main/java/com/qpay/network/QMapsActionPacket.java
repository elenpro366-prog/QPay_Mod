
package com.qpay.network;

import com.qpay.maps.QMapsSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class QMapsActionPacket {

    private static final int CREATE_ROAD = 0;
    private static final int ADD_INTERSECTION = 1;
    private static final int DELETE_ROAD = 2;
    private static final int DELETE_INTERSECTION = 3;
    private static final int CREATE_MAP_OBJECT = 4;
    private static final int DELETE_MAP_OBJECT = 5;

    private final int action;
    private final String roadName;
    private final boolean oneWay;
    private final long roadId;
    private final List<BlockPos> points;

    private QMapsActionPacket(
            int action,
            String roadName,
            boolean oneWay,
            long roadId,
            List<BlockPos> points
    ) {
        this.action = action;
        this.roadName = roadName == null ? "" : roadName;
        this.oneWay = oneWay;
        this.roadId = roadId;
        this.points = new ArrayList<>();

        if (points != null) {
            for (BlockPos point : points) {
                this.points.add(point.immutable());
            }
        }
    }

    public static QMapsActionPacket createRoad(
            String name,
            boolean oneWay,
            List<BlockPos> points
    ) {
        return new QMapsActionPacket(
                CREATE_ROAD, name, oneWay, 0L, points
        );
    }

    public static QMapsActionPacket addIntersection(BlockPos position) {
        return new QMapsActionPacket(
                ADD_INTERSECTION, "", false, 0L, List.of(position)
        );
    }

    public static QMapsActionPacket deleteRoad(long roadId) {
        return new QMapsActionPacket(
                DELETE_ROAD, "", false, roadId, null
        );
    }

    public static QMapsActionPacket deleteIntersection(BlockPos position) {
        return new QMapsActionPacket(
                DELETE_INTERSECTION, "", false, 0L, List.of(position)
        );
    }

    public static QMapsActionPacket createMapObject(
            String name,
            BlockPos position
    ) {
        return new QMapsActionPacket(
                CREATE_MAP_OBJECT,
                name,
                false,
                0L,
                List.of(position)
        );
    }

    public static QMapsActionPacket deleteMapObject(long objectId) {
        return new QMapsActionPacket(
                DELETE_MAP_OBJECT,
                "",
                false,
                objectId,
                null
        );
    }

    public static void encode(
            QMapsActionPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeVarInt(packet.action);
        buffer.writeUtf(packet.roadName, 48);
        buffer.writeBoolean(packet.oneWay);
        buffer.writeLong(packet.roadId);
        buffer.writeVarInt(packet.points.size());

        for (BlockPos point : packet.points) {
            buffer.writeBlockPos(point);
        }
    }

    public static QMapsActionPacket decode(FriendlyByteBuf buffer) {
        int action = buffer.readVarInt();
        String roadName = buffer.readUtf(48);
        boolean oneWay = buffer.readBoolean();
        long roadId = buffer.readLong();
        int pointCount = buffer.readVarInt();

        if (action < CREATE_ROAD || action > DELETE_MAP_OBJECT) {
            throw new IllegalArgumentException("Invalid QMaps action");
        }

        if (pointCount < 0 || pointCount > 12) {
            throw new IllegalArgumentException("Invalid QMaps point count");
        }

        List<BlockPos> points = new ArrayList<>();

        for (int i = 0; i < pointCount; i++) {
            points.add(buffer.readBlockPos());
        }

        return new QMapsActionPacket(
                action,
                roadName,
                oneWay,
                roadId,
                points
        );
    }

    public static void handle(
            QMapsActionPacket packet,
            Supplier<NetworkEvent.Context> contextSupplier
    ) {
        NetworkEvent.Context context = contextSupplier.get();

        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();

            if (player == null
                    || !player.getLevel().dimension().equals(Level.OVERWORLD)
                    || !player.getAbilities().instabuild) {
                return;
            }

            QMapsSavedData data = QMapsSavedData.get(player.getLevel());

            switch (packet.action) {
                case CREATE_ROAD:
                    createRoad(packet, player, data);
                    break;

                case ADD_INTERSECTION:
                    addIntersection(packet, player, data);
                    break;

                case DELETE_ROAD:
                    deleteRoad(packet, data);
                    break;

                case DELETE_INTERSECTION:
                    deleteIntersection(packet, data);
                    break;

                case CREATE_MAP_OBJECT:
                    createMapObject(packet, player, data);
                    break;

                case DELETE_MAP_OBJECT:
                    deleteMapObject(packet, data);
                    break;

                default:
                    break;
            }
        });

        context.setPacketHandled(true);
    }

    private static void createRoad(
            QMapsActionPacket packet,
            ServerPlayer player,
            QMapsSavedData data
    ) {
        if (packet.roadName.isBlank()
                || packet.roadName.length() > 32
                || packet.points.size() < 2
                || packet.points.size() > 12) {
            return;
        }

        List<BlockPos> validatedPoints = new ArrayList<>();

        for (BlockPos point : packet.points) {
            if (!isValidPosition(player, point)) {
                return;
            }
            validatedPoints.add(point.immutable());
        }

        QMapsSavedData.Road road = data.addRoad(
                packet.roadName,
                validatedPoints,
                packet.oneWay,
                player.getUUID()
        );

        if (road != null) {
            syncMap(data);
        }
    }

    private static void addIntersection(
            QMapsActionPacket packet,
            ServerPlayer player,
            QMapsSavedData data
    ) {
        if (packet.points.size() != 1) {
            return;
        }

        BlockPos position = packet.points.get(0);

        if (isValidPosition(player, position)
                && data.addIntersection(position)) {
            syncMap(data);
        }
    }

    private static void deleteRoad(
            QMapsActionPacket packet,
            QMapsSavedData data
    ) {
        if (packet.roadId > 0L && packet.points.isEmpty()
                && data.removeRoad(packet.roadId)) {
            syncMap(data);
        }
    }

    private static void deleteIntersection(
            QMapsActionPacket packet,
            QMapsSavedData data
    ) {
        if (packet.points.size() == 1
                && packet.roadId == 0L
                && data.removeIntersection(packet.points.get(0))) {
            syncMap(data);
        }
    }

    private static void createMapObject(
            QMapsActionPacket packet,
            ServerPlayer player,
            QMapsSavedData data
    ) {
        if (packet.roadName.isBlank()
                || packet.roadName.length() > 48
                || packet.points.size() != 1) {
            return;
        }

        BlockPos position = packet.points.get(0);

        if (!isValidPosition(player, position)) {
            return;
        }

        if (data.addMapObject(
                packet.roadName,
                position,
                player.getUUID()
        ) != null) {
            syncMap(data);
        }
    }

    private static void deleteMapObject(
            QMapsActionPacket packet,
            QMapsSavedData data
    ) {
        if (packet.roadId > 0L
                && packet.points.isEmpty()
                && data.removeMapObject(packet.roadId)) {
            syncMap(data);
        }
    }

    private static boolean isValidPosition(
            ServerPlayer player,
            BlockPos position
    ) {
        if (position == null) {
            return false;
        }

        if (!player.getLevel().isInWorldBounds(position)) {
            return false;
        }

        if (!player.getLevel().getWorldBorder().isWithinBounds(position)) {
            return false;
        }

        if (!player.getLevel().hasChunkAt(position)) {
            return false;
        }

        int surfaceY = player.getLevel().getHeight(
                Heightmap.Types.WORLD_SURFACE,
                position.getX(),
                position.getZ()
        ) - 1;

        return Math.abs(position.getY() - surfaceY) <= 3;
    }

    private static void syncMap(QMapsSavedData data) {
        QPayNetwork.CHANNEL.send(
                PacketDistributor.ALL.noArg(),
                new QMapsDataSyncPacket(
                        data.getRoads(),
                        data.getIntersections(),
                        data.getMapObjects()
                )
        );
    }
}
