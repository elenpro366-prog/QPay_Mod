
package com.qpay.network;

import com.qpay.maps.QMapsSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class QMapsActionPacket {

    private static final int CREATE_ROAD = 0;
    private static final int ADD_INTERSECTION = 1;

    private final int action;
    private final String roadName;
    private final boolean oneWay;
    private final List<BlockPos> points;

    public QMapsActionPacket(
            int action,
            String roadName,
            boolean oneWay,
            List<BlockPos> points
    ) {
        this.action = action;
        this.roadName = roadName == null ? "" : roadName;
        this.oneWay = oneWay;

        this.points = points == null
                ? new ArrayList<>()
                : new ArrayList<>(points);
    }

    public static QMapsActionPacket createRoad(
            String name,
            boolean oneWay,
            List<BlockPos> points
    ) {
        return new QMapsActionPacket(
                CREATE_ROAD,
                name,
                oneWay,
                points
        );
    }

    public static QMapsActionPacket addIntersection(
            BlockPos position
    ) {
        List<BlockPos> points = new ArrayList<>();
        points.add(position);

        return new QMapsActionPacket(
                ADD_INTERSECTION,
                "",
                false,
                points
        );
    }

    public static void encode(
            QMapsActionPacket packet,
            FriendlyByteBuf buffer
    ) {
        buffer.writeVarInt(packet.action);
        buffer.writeUtf(packet.roadName, 32);
        buffer.writeBoolean(packet.oneWay);
        buffer.writeVarInt(packet.points.size());

        for (BlockPos point : packet.points) {
            buffer.writeBlockPos(point);
        }
    }

    public static QMapsActionPacket decode(
            FriendlyByteBuf buffer
    ) {
        int action = buffer.readVarInt();
        String roadName = buffer.readUtf(32);
        boolean oneWay = buffer.readBoolean();
        int count = buffer.readVarInt();

        if (action < CREATE_ROAD || action > ADD_INTERSECTION) {
            throw new IllegalArgumentException(
                    "Invalid QMaps action"
            );
        }

        if (count < 1 || count > 12) {
            throw new IllegalArgumentException(
                    "Invalid QMaps point count"
            );
        }

        if (action == CREATE_ROAD && count < 2) {
            throw new IllegalArgumentException(
                    "A road requires at least two points"
            );
        }

        if (action == ADD_INTERSECTION && count != 1) {
            throw new IllegalArgumentException(
                    "An intersection requires one point"
            );
        }

        List<BlockPos> points = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            points.add(buffer.readBlockPos());
        }

        return new QMapsActionPacket(
                action,
                roadName,
                oneWay,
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

            if (player == null) {
                return;
            }

            if (!player.getAbilities().instabuild) {
                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                "QMaps: редактор доступен только в творческом режиме"
                        )
                );
                return;
            }

            ServerLevel level = player.getLevel();

            if (level.dimension() != Level.OVERWORLD) {
                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                "QMaps доступен только в Верхнем мире"
                        )
                );
                return;
            }

            List<BlockPos> surfacePoints = new ArrayList<>();

            for (BlockPos point : packet.points) {
                BlockPos checkPosition = new BlockPos(
                        point.getX(),
                        level.getMinBuildHeight(),
                        point.getZ()
                );

                if (!level.getWorldBorder().isWithinBounds(point)
                        || !level.hasChunkAt(checkPosition)) {

                    player.sendSystemMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "QMaps: один из участков карты ещё не загружен"
                            )
                    );
                    return;
                }

                int surfaceY = level.getHeight(
                        Heightmap.Types.WORLD_SURFACE,
                        point.getX(),
                        point.getZ()
                ) - 1;

                surfaceY = Math.max(
                        level.getMinBuildHeight(),
                        surfaceY
                );

                surfacePoints.add(
                        new BlockPos(
                                point.getX(),
                                surfaceY,
                                point.getZ()
                        )
                );
            }

            QMapsSavedData data = QMapsSavedData.get(level);

            if (packet.action == CREATE_ROAD) {

                QMapsSavedData.Road road = data.addRoad(
                        packet.roadName,
                        surfacePoints,
                        packet.oneWay,
                        player.getUUID()
                );

                if (road == null) {
                    player.sendSystemMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "QMaps: не удалось создать дорогу"
                            )
                    );
                } else {
                    player.sendSystemMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "QMaps: дорога «"
                                            + road.getName()
                                            + "» сохранена"
                            )
                    );
                }

            } else if (packet.action == ADD_INTERSECTION) {

                boolean added = data.addIntersection(
                        surfacePoints.get(0)
                );

                player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                added
                                        ? "QMaps: перекрёсток сохранён"
                                        : "QMaps: эта точка уже отмечена"
                        )
                );
            }
        });

        context.setPacketHandled(true);
    }
}
