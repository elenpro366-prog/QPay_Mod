package com.qpay.client;

import java.util.ArrayList;
import java.util.List;

public class ClientKarwaData {

    private static final List<KarwaOrderView> orders = new ArrayList<>();

    public static void setOrders(List<KarwaOrderView> newOrders) {
        orders.clear();

        if (newOrders != null) {
            orders.addAll(newOrders);
        }
    }

    public static List<KarwaOrderView> getOrders() {
        return new ArrayList<>(orders);
    }

    public static KarwaOrderView getOrder(long id) {
        for (KarwaOrderView order : orders) {
            if (order.id == id) {
                return order;
            }
        }

        return null;
    }

    public static void reset() {
        orders.clear();
    }

    public static class KarwaOrderView {

        public final long id;

        public final String passengerName;
        public final String driverName;
        public final String driverPlate;

        public final double pickupX;
        public final double pickupY;
        public final double pickupZ;

        public final double destinationX;
        public final double destinationY;
        public final double destinationZ;

        public final double distance;
        public final long fare;

        public final String status;

        public final double driverX;
        public final double driverY;
        public final double driverZ;
        public final boolean hasDriverPosition;

        public KarwaOrderView(
                long id,
                String passengerName,
                String driverName,
                String driverPlate,
                double pickupX,
                double pickupY,
                double pickupZ,
                double destinationX,
                double destinationY,
                double destinationZ,
                double distance,
                long fare,
                String status,
                double driverX,
                double driverY,
                double driverZ,
                boolean hasDriverPosition
        ) {
            this.id = id;

            this.passengerName = passengerName;
            this.driverName = driverName;
            this.driverPlate = driverPlate;

            this.pickupX = pickupX;
            this.pickupY = pickupY;
            this.pickupZ = pickupZ;

            this.destinationX = destinationX;
            this.destinationY = destinationY;
            this.destinationZ = destinationZ;

            this.distance = distance;
            this.fare = fare;

            this.status = status;

            this.driverX = driverX;
            this.driverY = driverY;
            this.driverZ = driverZ;
            this.hasDriverPosition = hasDriverPosition;
        }
    }
}