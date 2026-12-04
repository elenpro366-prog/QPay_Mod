
package com.qpay.client;

import java.util.ArrayList;
import java.util.List;

public class ClientBankData {

    private static String accountNumber = "Загрузка...";
    private static long balance = 0L;
    private static String cardType = "Standard";

    private static final List<String> transactions = new ArrayList<>();

    public static void set(
            String newAccountNumber,
            long newBalance,
            String newCardType
    ) {
        accountNumber = newAccountNumber;
        balance = newBalance;
        cardType = newCardType;
    }

    public static void setTransactions(List<String> newTransactions) {
        transactions.clear();

        if (newTransactions != null) {
            transactions.addAll(newTransactions);
        }
    }

    public static void set(
            String newAccountNumber,
            long newBalance,
            String newCardType,
            List<String> newTransactions
    ) {
        set(newAccountNumber, newBalance, newCardType);
        setTransactions(newTransactions);
    }

    public static String getAccountNumber() {
        return accountNumber;
    }

    public static long getBalance() {
        return balance;
    }

    public static String getCardType() {
        return cardType;
    }

    public static List<String> getTransactions() {
        return new ArrayList<>(transactions);
    }

    public static void reset() {
        accountNumber = "Загрузка...";
        balance = 0L;
        cardType = "Standard";
        transactions.clear();
    }
}
