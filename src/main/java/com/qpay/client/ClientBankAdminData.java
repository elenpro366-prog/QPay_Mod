
package com.qpay.client;

public class ClientBankAdminData {

    private static boolean success;
    private static String message = "";
    private static String playerInfo = "";
    private static long balance;
    private static String cardType = "";

    public static void set(
            boolean newSuccess,
            String newMessage,
            String newPlayerInfo,
            long newBalance,
            String newCardType
    ) {
        success = newSuccess;
        message = newMessage;
        playerInfo = newPlayerInfo;
        balance = newBalance;
        cardType = newCardType;
    }

    public static boolean isSuccess() {
        return success;
    }

    public static String getMessage() {
        return message;
    }

    public static String getPlayerInfo() {
        return playerInfo;
    }

    public static long getBalance() {
        return balance;
    }

    public static String getCardType() {
        return cardType;
    }

    public static void reset() {
        success = false;
        message = "";
        playerInfo = "";
        balance = 0L;
        cardType = "";
    }
}
