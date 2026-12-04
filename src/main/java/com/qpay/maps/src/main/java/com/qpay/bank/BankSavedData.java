
package com.qpay.bank;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class BankSavedData extends SavedData {

    private static final String DATA_NAME = "qpay_bank_data";

    private final Map<UUID, BankAccount> accounts = new HashMap<>();
    private final Set<String> usedNumbers = new HashSet<>();

    public static BankSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(
                        BankSavedData::load,
                        BankSavedData::new,
                        DATA_NAME
                );
    }

    public BankSavedData() {
    }

    public static BankSavedData load(CompoundTag tag) {
        BankSavedData data = new BankSavedData();

        ListTag accountList = tag.getList("Accounts", Tag.TAG_COMPOUND);

        for (int i = 0; i < accountList.size(); i++) {
            CompoundTag accountTag = accountList.getCompound(i);

            UUID playerUUID = accountTag.getUUID("PlayerUUID");

            BankAccount account = new BankAccount(
                    accountTag.getString("AccountNumber"),
                    accountTag.getLong("Balance"),
                    accountTag.getString("CardType"),
                    accountTag.getString("PlayerName")
            );

            ListTag transactionList =
                    accountTag.getList("Transactions", Tag.TAG_COMPOUND);

            for (int j = 0; j < transactionList.size(); j++) {
                CompoundTag transactionTag =
                        transactionList.getCompound(j);

                account.transactions.add(new Transaction(
                        transactionTag.getLong("Amount"),
                        transactionTag.getString("Description"),
                        transactionTag.getLong("WorldTime")
                ));
            }

            data.accounts.put(playerUUID, account);
            data.usedNumbers.add(account.getAccountNumber());
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag accountList = new ListTag();

        for (Map.Entry<UUID, BankAccount> entry : accounts.entrySet()) {
            CompoundTag accountTag = new CompoundTag();

            accountTag.putUUID("PlayerUUID", entry.getKey());
            accountTag.putString(
                    "AccountNumber",
                    entry.getValue().getAccountNumber()
            );
            accountTag.putLong(
                    "Balance",
                    entry.getValue().getBalance()
            );
            accountTag.putString(
                    "CardType",
                    entry.getValue().getCardType()
            );
            accountTag.putString(
                    "PlayerName",
                    entry.getValue().getPlayerName()
            );

            ListTag transactionList = new ListTag();

            for (Transaction transaction : entry.getValue().transactions) {
                CompoundTag transactionTag = new CompoundTag();

                transactionTag.putLong("Amount", transaction.getAmount());
                transactionTag.putString(
                        "Description",
                        transaction.getDescription()
                );
                transactionTag.putLong(
                        "WorldTime",
                        transaction.getWorldTime()
                );

                transactionList.add(transactionTag);
            }

            accountTag.put("Transactions", transactionList);
            accountList.add(accountTag);
        }

        tag.put("Accounts", accountList);
        return tag;
    }

    public BankAccount getOrCreateAccount(UUID playerUUID) {
        return getOrCreateAccount(playerUUID, "Unknown");
    }

    public BankAccount getOrCreateAccount(
            UUID playerUUID,
            String playerName
    ) {
        BankAccount account = accounts.get(playerUUID);

        if (account == null) {
            account = new BankAccount(
                    generateAccountNumber(),
                    0L,
                    "Standard",
                    playerName
            );

            accounts.put(playerUUID, account);
            setDirty();

        } else if (playerName != null
                && !playerName.isBlank()
                && !playerName.equals(account.getPlayerName())) {

            account.playerName = playerName;
            setDirty();
        }

        return account;
    }

    public BankAccount getAccount(UUID playerUUID) {
        return accounts.get(playerUUID);
    }

    public BankAccount findAccount(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }

        String value = search.trim();

        for (BankAccount account : accounts.values()) {
            if (account.getAccountNumber().equalsIgnoreCase(value)
                    || account.getPlayerName().equalsIgnoreCase(value)) {
                return account;
            }
        }

        return null;
    }

    public UUID findPlayerUUID(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }

        String value = search.trim();

        for (Map.Entry<UUID, BankAccount> entry : accounts.entrySet()) {
            BankAccount account = entry.getValue();

            if (account.getAccountNumber().equalsIgnoreCase(value)
                    || account.getPlayerName().equalsIgnoreCase(value)) {
                return entry.getKey();
            }
        }

        return null;
    }

    public boolean changeBalance(
            UUID playerUUID,
            long amount,
            String description,
            long worldTime
    ) {
        BankAccount account = accounts.get(playerUUID);

        if (account == null || amount == Long.MIN_VALUE) {
            return false;
        }

        long newBalance;

        try {
            newBalance = Math.addExact(account.getBalance(), amount);
        } catch (ArithmeticException exception) {
            return false;
        }

        if (newBalance < 0) {
            return false;
        }

        account.balance = newBalance;

        account.transactions.add(new Transaction(
                amount,
                description,
                worldTime
        ));

        setDirty();
        return true;
    }

    public boolean setCardType(UUID playerUUID, String cardType) {
        if (cardType == null || cardType.isBlank()) {
            return false;
        }

        BankAccount account = accounts.get(playerUUID);

        if (account == null) {
            return false;
        }

        account.cardType = cardType;
        setDirty();

        return true;
    }

    private String generateAccountNumber() {
        String number;

        do {
            int first = ThreadLocalRandom.current().nextInt(10000);
            int second = ThreadLocalRandom.current().nextInt(10000);

            number = String.format("%04d-%04d", first, second);

        } while (usedNumbers.contains(number));

        usedNumbers.add(number);
        return number;
    }

    public static class BankAccount {

        private final String accountNumber;
        private long balance;
        private String cardType;
        private String playerName;

        private final List<Transaction> transactions = new ArrayList<>();

        public BankAccount(
                String accountNumber,
                long balance,
                String cardType,
                String playerName
        ) {
            this.accountNumber = accountNumber;
            this.balance = balance;
            this.cardType = cardType;
            this.playerName = playerName;
        }

        public String getAccountNumber() {
            return accountNumber;
        }

        public long getBalance() {
            return balance;
        }

        public String getCardType() {
            return cardType;
        }

        public String getPlayerName() {
            return playerName;
        }

        public List<Transaction> getTransactions() {
            return new ArrayList<>(transactions);
        }
    }

    public static class Transaction {

        private final long amount;
        private final String description;
        private final long worldTime;

        public Transaction(
                long amount,
                String description,
                long worldTime
        ) {
            this.amount = amount;
            this.description = description;
            this.worldTime = worldTime;
        }

        public long getAmount() {
            return amount;
        }

        public String getDescription() {
            return description;
        }

        public long getWorldTime() {
            return worldTime;
        }
    }
}
