
package com.qpay.karwa;

import com.qpay.bank.BankSavedData;
import com.qpay.client.ClientQMapsData;
import com.qpay.client.QMapsRoutePlanner;
import com.qpay.maps.QMapsSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class KarwaSavedData extends SavedData {

    private static final String DATA_NAME = "qpay_karwa";

    private final Map<Long, KarwaOrder> orders = new HashMap<>();
    private final Map<UUID, String> driverPlates = new HashMap<>();

    private long nextOrderId = 1L;

    public KarwaSavedData() {
    }

    public static KarwaSavedData get(ServerPlayer player) {
        return player.getServer()
                .overworld()
                .getDataStorage()
                .computeIfAbsent(
                        KarwaSavedData::load,
                        KarwaSavedData::new,
                        DATA_NAME
                );
    }

    public static KarwaSavedData load(CompoundTag tag) {
        KarwaSavedData data = new KarwaSavedData();

        data.nextOrderId = Math.max(1L, tag.getLong("NextOrderId"));

        ListTag orderList = tag.getList("Orders", 10);

        for (int i = 0; i < orderList.size(); i++) {
            CompoundTag orderTag = orderList.getCompound(i);

            try {
                KarwaOrder order = KarwaOrder.load(orderTag);

                if (order.isActive()) {
                    data.orders.put(order.id, order);
                }

                data.nextOrderId = Math.max(
                        data.nextOrderId,
                        order.id + 1L
                );
            } catch (Exception ignored) {
                // Повреждённая запись не мешает загрузке остальных заказов.
            }
        }

        ListTag plateList = tag.getList("DriverPlates", 10);

        for (int i = 0; i < plateList.size(); i++) {
            CompoundTag plateTag = plateList.getCompound(i);

            try {
                UUID playerId = plateTag.getUUID("Player");
                String plate = plateTag.getString("Plate");

                if (!plate.isBlank()) {
                    data.driverPlates.put(playerId, plate);
                }
            } catch (Exception ignored) {
                // Пропускаем некорректную запись.
            }
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLong("NextOrderId", nextOrderId);

        ListTag orderList = new ListTag();

        for (KarwaOrder order : orders.values()) {
            orderList.add(order.save());
        }

        tag.put("Orders", orderList);

        ListTag plateList = new ListTag();

        for (Map.Entry<UUID, String> entry : driverPlates.entrySet()) {
            CompoundTag plateTag = new CompoundTag();

            plateTag.putUUID("Player", entry.getKey());
            plateTag.putString("Plate", entry.getValue());

            plateList.add(plateTag);
        }

        tag.put("DriverPlates", plateList);

        return tag;
    }

    /**
     * Старый способ создания заказа.
     * Точка посадки берётся из положения игрока.
     */
    public synchronized KarwaOrder createOrder(
            ServerPlayer passenger,
            double destinationX,
            double destinationY,
            double destinationZ
    ) {
        if (passenger == null) {
            return null;
        }

        return createOrderInternal(
                passenger,
                passenger.getX(),
                passenger.getY(),
                passenger.getZ(),
                destinationX,
                destinationY,
                destinationZ
        );
    }

    /**
     * Создание заказа с выбранными пассажиром точками
     * посадки и высадки.
     *
     * Высота обеих точек определяется сервером по поверхности мира.
     */
    public synchronized KarwaOrder createOrderAt(
            ServerPlayer passenger,
            double pickupX,
            double pickupZ,
            double destinationX,
            double destinationZ
    ) {
        if (passenger == null || !isOverworld(passenger)) {
            return null;
        }

        if (!isValidCoordinate(pickupX)
                || !isValidCoordinate(pickupZ)
                || !isValidCoordinate(destinationX)
                || !isValidCoordinate(destinationZ)) {
            return null;
        }

        int pickupBlockX = (int) Math.floor(pickupX);
        int pickupBlockZ = (int) Math.floor(pickupZ);
        int destinationBlockX = (int) Math.floor(destinationX);
        int destinationBlockZ = (int) Math.floor(destinationZ);

        int pickupY = passenger.level.getHeight(
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                pickupBlockX,
                pickupBlockZ
        );

        int destinationY = passenger.level.getHeight(
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                destinationBlockX,
                destinationBlockZ
        );

        return createOrderInternal(
                passenger,
                pickupX,
                pickupY,
                pickupZ,
                destinationX,
                destinationY,
                destinationZ
        );
    }

    private synchronized KarwaOrder createOrderInternal(
            ServerPlayer passenger,
            double pickupX,
            double pickupY,
            double pickupZ,
            double destinationX,
            double destinationY,
            double destinationZ
    ) {
        if (!isOverworld(passenger)) {
            return null;
        }

        if (!isValidCoordinate(pickupX)
                || !isValidCoordinate(pickupZ)
                || !isValidCoordinate(destinationX)
                || !isValidCoordinate(destinationZ)
                || !Double.isFinite(pickupY)
                || !Double.isFinite(destinationY)) {
            return null;
        }

        if (hasActivePassengerOrder(passenger.getUUID())) {
            return null;
        }

        QMapsSavedData maps = QMapsSavedData.get(
                passenger.getLevel()
        );

        List<ClientQMapsData.RoadView> routeRoads = new ArrayList<>();

        for (QMapsSavedData.Road road : maps.getRoads()) {
            routeRoads.add(new ClientQMapsData.RoadView(
                    road.getId(),
                    road.getName(),
                    road.getPoints(),
                    road.isOneWay()
            ));
        }

        QMapsRoutePlanner.Route route = QMapsRoutePlanner.findRoute(
                routeRoads,
                maps.getIntersections(),
                pickupX,
                pickupZ,
                destinationX,
                destinationZ
        );

        if (route == null) {
            return null;
        }

        double routeDistance = route.getDistance();

        if (!Double.isFinite(routeDistance)
                || routeDistance < 1.0D
                || routeDistance > 100000.0D) {
            return null;
        }

        long fare = calculateFare(routeDistance);
        long id = nextOrderId++;

        KarwaOrder order = new KarwaOrder(
                id,
                passenger.getUUID(),
                passenger.getGameProfile().getName(),
                pickupX,
                pickupY,
                pickupZ,
                destinationX,
                destinationY,
                destinationZ,
                routeDistance,
                fare
        );

        orders.put(id, order);
        setDirty();

        return order;
    }

    private static boolean isValidCoordinate(double value) {
        return Double.isFinite(value)
                && Math.abs(value) <= 30000000.0D;
    }

    /**
     * Водитель принимает заказ.
     * Списание средств происходит только здесь.
     */
    public synchronized boolean acceptOrder(
            ServerPlayer driver,
            long orderId
    ) {
        if (!isOverworld(driver)) {
            return false;
        }

        KarwaOrder order = orders.get(orderId);

        if (order == null || !order.isWaiting()) {
            return false;
        }

        if (order.passengerId.equals(driver.getUUID())) {
            return false;
        }

        if (order.declinedBy.contains(driver.getUUID())) {
            return false;
        }

        if (hasActiveDriverOrder(driver.getUUID())) {
            return false;
        }

        String plate = driverPlates.get(driver.getUUID());

        if (plate == null || plate.isBlank()) {
            return false;
        }

        BankSavedData bankData = BankSavedData.get(
                driver.getLevel()
        );

        bankData.getOrCreateAccount(
                order.passengerId,
                order.passengerName
        );

        BankSavedData.BankAccount account =
                bankData.getAccount(order.passengerId);

        if (account == null || account.getBalance() < order.fare) {
            return false;
        }

        boolean charged = bankData.changeBalance(
                order.passengerId,
                -order.fare,
                "Karwa: поездка #" + order.id,
                driver.getLevel().getGameTime()
        );

        if (!charged) {
            return false;
        }

        order.driverId = driver.getUUID();
        order.driverName = driver.getGameProfile().getName();
        order.driverPlate = plate;
        order.status = OrderStatus.ACCEPTED;

        order.driverX = driver.getX();
        order.driverY = driver.getY();
        order.driverZ = driver.getZ();
        order.hasDriverPosition = true;

        setDirty();

        return true;
    }

    /**
     * Водитель скрывает заказ из своего списка.
     * Для остальных водителей заказ остаётся доступным.
     */
    public synchronized boolean declineOrder(
            ServerPlayer driver,
            long orderId
    ) {
        if (!isOverworld(driver)) {
            return false;
        }

        KarwaOrder order = orders.get(orderId);

        if (order == null || !order.isWaiting()) {
            return false;
        }

        if (order.passengerId.equals(driver.getUUID())) {
            return false;
        }

        if (hasActiveDriverOrder(driver.getUUID())) {
            return false;
        }

        String plate = driverPlates.get(driver.getUUID());

        if (plate == null || plate.isBlank()) {
            return false;
        }

        boolean added = order.declinedBy.add(driver.getUUID());

        if (added) {
            setDirty();
        }

        return true;
    }

    /**
     * Обновляет координаты активного водителя.
     */
    public synchronized boolean updateDriverPosition(
            ServerPlayer driver
    ) {
        if (!isOverworld(driver)) {
            return false;
        }

        for (KarwaOrder order : orders.values()) {
            if (!driver.getUUID().equals(order.driverId)
                    || !order.isActive()) {
                continue;
            }

            double x = driver.getX();
            double y = driver.getY();
            double z = driver.getZ();

            if (!order.hasDriverPosition
                    || Math.abs(order.driverX - x) >= 0.5D
                    || Math.abs(order.driverY - y) >= 0.5D
                    || Math.abs(order.driverZ - z) >= 0.5D) {

                order.driverX = x;
                order.driverY = y;
                order.driverZ = z;
                order.hasDriverPosition = true;

                setDirty();
                return true;
            }

            return false;
        }

        return false;
    }

    /**
     * Меняет статус заказа.
     *
     * После завершения или отмены запись удаляется.
     */
    public synchronized boolean updateOrderStatus(
            ServerPlayer player,
            long orderId,
            OrderStatus newStatus
    ) {
        if (!isOverworld(player)) {
            return false;
        }

        KarwaOrder order = orders.get(orderId);

        if (order == null || newStatus == null) {
            return false;
        }

        boolean isPassenger = order.passengerId.equals(player.getUUID());
        boolean isDriver = order.driverId != null
                && order.driverId.equals(player.getUUID());

        if (!isPassenger && !isDriver) {
            return false;
        }

        if (newStatus == OrderStatus.PICKUP
                || newStatus == OrderStatus.IN_RIDE
                || newStatus == OrderStatus.COMPLETED) {
            if (!isDriver) {
                return false;
            }
        }

        if (newStatus == OrderStatus.CANCELLED) {
            if (!isPassenger && !isDriver) {
                return false;
            }

            if (order.status != OrderStatus.WAITING
                    && order.status != OrderStatus.ACCEPTED
                    && order.status != OrderStatus.PICKUP) {
                return false;
            }
        }

        if (!isValidTransition(order.status, newStatus)) {
            return false;
        }

        if (newStatus == OrderStatus.COMPLETED
                || newStatus == OrderStatus.CANCELLED) {
            orders.remove(orderId);
        } else {
            order.status = newStatus;
        }

        setDirty();

        return true;
    }

    private boolean isValidTransition(
            OrderStatus current,
            OrderStatus next
    ) {
        if (current == OrderStatus.WAITING) {
            return next == OrderStatus.ACCEPTED
                    || next == OrderStatus.CANCELLED;
        }

        if (current == OrderStatus.ACCEPTED) {
            return next == OrderStatus.PICKUP
                    || next == OrderStatus.CANCELLED;
        }

        if (current == OrderStatus.PICKUP) {
            return next == OrderStatus.IN_RIDE
                    || next == OrderStatus.CANCELLED;
        }

        if (current == OrderStatus.IN_RIDE) {
            return next == OrderStatus.COMPLETED;
        }

        return false;
    }

    public synchronized boolean setDriverPlate(
            ServerPlayer player,
            String plate
    ) {
        if (!isOverworld(player) || plate == null) {
            return false;
        }

        if (hasActiveDriverOrder(player.getUUID())) {
            return false;
        }

        String normalized = plate.trim().toUpperCase();

        if (normalized.length() < 2 || normalized.length() > 12) {
            return false;
        }

        if (!normalized.matches("[A-ZА-Я0-9 -]+")) {
            return false;
        }

        driverPlates.put(player.getUUID(), normalized);
        setDirty();

        return true;
    }

    public synchronized String getDriverPlate(UUID playerId) {
        return driverPlates.getOrDefault(playerId, "");
    }

    public synchronized KarwaOrder getOrder(long orderId) {
        return orders.get(orderId);
    }

    public synchronized List<KarwaOrder> getWaitingOrders() {
        List<KarwaOrder> result = new ArrayList<>();

        for (KarwaOrder order : orders.values()) {
            if (order.isWaiting()) {
                result.add(order);
            }
        }

        result.sort(Comparator.comparingLong(KarwaOrder::getId));
        return result;
    }

    public synchronized List<KarwaOrder> getWaitingOrdersForDriver(
            UUID driverId
    ) {
        List<KarwaOrder> result = new ArrayList<>();

        if (hasActiveDriverOrder(driverId)) {
            return result;
        }

        for (KarwaOrder order : orders.values()) {
            if (order.isWaiting()
                    && !order.passengerId.equals(driverId)
                    && !order.declinedBy.contains(driverId)) {
                result.add(order);
            }
        }

        result.sort(Comparator.comparingLong(KarwaOrder::getId));
        return result;
    }

    public synchronized List<KarwaOrder> getOrdersForPlayer(
            UUID playerId
    ) {
        List<KarwaOrder> result = new ArrayList<>();

        for (KarwaOrder order : orders.values()) {
            if (order.passengerId.equals(playerId)
                    || (order.driverId != null
                    && order.driverId.equals(playerId))) {
                result.add(order);
            }
        }

        result.sort(Comparator.comparingLong(KarwaOrder::getId).reversed());
        return result;
    }

    public synchronized boolean hasActivePassengerOrder(UUID playerId) {
        for (KarwaOrder order : orders.values()) {
            if (order.passengerId.equals(playerId)
                    && order.isActive()) {
                return true;
            }
        }

        return false;
    }

    public synchronized boolean hasActiveDriverOrder(UUID playerId) {
        for (KarwaOrder order : orders.values()) {
            if (playerId.equals(order.driverId)
                    && order.isActive()) {
                return true;
            }
        }

        return false;
    }

    private static boolean isOverworld(ServerPlayer player) {
        return player.level.dimension().equals(Level.OVERWORLD);
    }

    /**
     * 8 рублей за посадку + 1 рубль за каждые начатые 30 блоков.
     */
    public static long calculateFare(double distance) {
        long chargedBlocks = (long) Math.ceil(distance / 30.0D);
        return 8L + Math.max(0L, chargedBlocks);
    }

    public enum OrderStatus {
        WAITING,
        ACCEPTED,
        PICKUP,
        IN_RIDE,
        COMPLETED,
        CANCELLED
    }

    public static class KarwaOrder {

        private final long id;

        private final UUID passengerId;
        private final String passengerName;

        private UUID driverId;
        private String driverName = "";
        private String driverPlate = "";

        private final double pickupX;
        private final double pickupY;
        private final double pickupZ;

        private final double destinationX;
        private final double destinationY;
        private final double destinationZ;

        private final double distance;
        private final long fare;

        private OrderStatus status = OrderStatus.WAITING;

        private final Set<UUID> declinedBy = new HashSet<>();

        private double driverX;
        private double driverY;
        private double driverZ;
        private boolean hasDriverPosition;

        public KarwaOrder(
                long id,
                UUID passengerId,
                String passengerName,
                double pickupX,
                double pickupY,
                double pickupZ,
                double destinationX,
                double destinationY,
                double destinationZ,
                double distance,
                long fare
        ) {
            this.id = id;
            this.passengerId = passengerId;
            this.passengerName = passengerName;

            this.pickupX = pickupX;
            this.pickupY = pickupY;
            this.pickupZ = pickupZ;

            this.destinationX = destinationX;
            this.destinationY = destinationY;
            this.destinationZ = destinationZ;

            this.distance = distance;
            this.fare = fare;
        }

        public boolean isWaiting() {
            return status == OrderStatus.WAITING;
        }

        public boolean isActive() {
            return status == OrderStatus.WAITING
                    || status == OrderStatus.ACCEPTED
                    || status == OrderStatus.PICKUP
                    || status == OrderStatus.IN_RIDE;
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();

            tag.putLong("Id", id);

            tag.putUUID("PassengerId", passengerId);
            tag.putString("PassengerName", passengerName);

            if (driverId != null) {
                tag.putUUID("DriverId", driverId);
            }

            tag.putString("DriverName", driverName);
            tag.putString("DriverPlate", driverPlate);

            tag.putDouble("PickupX", pickupX);
            tag.putDouble("PickupY", pickupY);
            tag.putDouble("PickupZ", pickupZ);

            tag.putDouble("DestinationX", destinationX);
            tag.putDouble("DestinationY", destinationY);
            tag.putDouble("DestinationZ", destinationZ);

            tag.putDouble("Distance", distance);
            tag.putLong("Fare", fare);
            tag.putString("Status", status.name());

            ListTag declinedList = new ListTag();

            for (UUID playerId : declinedBy) {
                CompoundTag declinedTag = new CompoundTag();
                declinedTag.putUUID("Player", playerId);
                declinedList.add(declinedTag);
            }

            tag.put("DeclinedBy", declinedList);

            tag.putDouble("DriverX", driverX);
            tag.putDouble("DriverY", driverY);
            tag.putDouble("DriverZ", driverZ);
            tag.putBoolean("HasDriverPosition", hasDriverPosition);

            return tag;
        }

        private static KarwaOrder load(CompoundTag tag) {
            KarwaOrder order = new KarwaOrder(
                    tag.getLong("Id"),
                    tag.getUUID("PassengerId"),
                    tag.getString("PassengerName"),
                    tag.getDouble("PickupX"),
                    tag.getDouble("PickupY"),
                    tag.getDouble("PickupZ"),
                    tag.getDouble("DestinationX"),
                    tag.getDouble("DestinationY"),
                    tag.getDouble("DestinationZ"),
                    tag.getDouble("Distance"),
                    tag.getLong("Fare")
            );

            if (tag.hasUUID("DriverId")) {
                order.driverId = tag.getUUID("DriverId");
            }

            order.driverName = tag.getString("DriverName");
            order.driverPlate = tag.getString("DriverPlate");

            try {
                order.status = OrderStatus.valueOf(
                        tag.getString("Status")
                );
            } catch (IllegalArgumentException ignored) {
                order.status = OrderStatus.CANCELLED;
            }

            ListTag declinedList = tag.getList("DeclinedBy", 10);

            for (int i = 0; i < declinedList.size(); i++) {
                CompoundTag declinedTag = declinedList.getCompound(i);

                if (declinedTag.hasUUID("Player")) {
                    order.declinedBy.add(
                            declinedTag.getUUID("Player")
                    );
                }
            }

            order.driverX = tag.getDouble("DriverX");
            order.driverY = tag.getDouble("DriverY");
            order.driverZ = tag.getDouble("DriverZ");
            order.hasDriverPosition =
                    tag.getBoolean("HasDriverPosition");

            return order;
        }

        public long getId() {
            return id;
        }

        public UUID getPassengerId() {
            return passengerId;
        }

        public String getPassengerName() {
            return passengerName;
        }

        public UUID getDriverId() {
            return driverId;
        }

        public String getDriverName() {
            return driverName;
        }

        public String getDriverPlate() {
            return driverPlate;
        }

        public double getPickupX() {
            return pickupX;
        }

        public double getPickupY() {
            return pickupY;
        }

        public double getPickupZ() {
            return pickupZ;
        }

        public double getDestinationX() {
            return destinationX;
        }

        public double getDestinationY() {
            return destinationY;
        }

        public double getDestinationZ() {
            return destinationZ;
        }

        public double getDistance() {
            return distance;
        }

        public long getFare() {
            return fare;
        }

        public OrderStatus getStatus() {
            return status;
        }

        public double getDriverX() {
            return driverX;
        }

        public double getDriverY() {
            return driverY;
        }

        public double getDriverZ() {
            return driverZ;
        }

        public boolean hasDriverPosition() {
            return hasDriverPosition;
        }
    }
}
