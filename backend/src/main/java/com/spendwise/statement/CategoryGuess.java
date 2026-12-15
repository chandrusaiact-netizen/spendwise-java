package com.spendwise.statement;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** A first guess from the words in a bank narration. The user can change it before saving. */
final class CategoryGuess {
    private static final Map<String, Pattern> EXPENSE = new LinkedHashMap<>();
    private static final Map<String, Pattern> INCOME = new LinkedHashMap<>();

    static {
        put(EXPENSE, "Travel", "irctc|indigo|air ?india|akasa|spicejet|makemytrip|goibibo|cleartrip|ixigo|redbus|oyo|airbnb|agoda|railway\\w*|airline\\w*|airways");
        put(EXPENSE, "Healthcare", "pharm\\w*|chemist\\w*|medical\\w*|hospital\\w*|clinic\\w*|apollo|medplus|netmeds|1mg|practo|diagnostic\\w*|dental");
        put(EXPENSE, "Education", "school|college|university|tuition|academy|udemy|coursera|byju\\w*|unacademy|stationery|books?|exam");
        put(EXPENSE, "Entertainment", "netflix|spotify|hotstar|jiohotstar|prime ?video|youtube|bookmyshow|pvr\\w*|inox|cinema\\w*|movies?|steam|playstation|gaana|sonyliv");
        put(EXPENSE, "Food", "swiggy\\w*|zomato\\w*|restaurant\\w*|cafe|coffee|pizza|burger|kitchen|foods?|bakery|dhaba|biryani|tea|groc\\w*|supermarket|bigbasket|blinkit|zepto\\w*|dmart|kfc|mcdonald\\w*|domino\\w*|starbucks|juice|sweets|milk|dairy|kirana|provision\\w*");
        put(EXPENSE, "Transportation", "uber\\w*|ola|olacabs|rapido\\w*|metro|fuel\\w*|petrol\\w*|diesel|fastag|toll|parking|taxi|cabs?|indian ?oil|iocl|hpcl|bpcl|filling station");
        put(EXPENSE, "Rent", "rent|landlord|house ?rent|nobroker");
        put(EXPENSE, "Bills", "electric\\w*|bescom|tneb|tangedco|msedcl|bses|water|broadband|recharge\\w*|airtel\\w*|jio|vodafone|bsnl|act ?fibernet|gas|lpg|insurance|lic|dth|tata ?play|emi|postpaid|prepaid|billdesk|charges?|chrgs?");
        put(EXPENSE, "Shopping", "amazon\\w*|flipkart\\w*|myntra\\w*|meesho|ajio|nykaa|decathlon|croma|reliance|trends|lifestyle|ikea|mall|fashion\\w*|stores?|mart|textiles?|jewell?er\\w*|electronics");
        put(INCOME, "Salary", "salary|sal|payroll|wages|stipend");
        put(INCOME, "Investments", "interest|int\\.? ?pd|dividend|div|zerodha|groww|mutual ?fund|redemption");
    }

    private CategoryGuess() {
    }

    private static void put(Map<String, Pattern> map, String category, String words) {
        // Whole words only: "ola" must not match a person called Nicola.
        map.put(category, Pattern.compile("(?<![a-z0-9])(?:" + words + ")(?![a-z0-9])", Pattern.CASE_INSENSITIVE));
    }

    static String of(String type, String text) {
        boolean income = "income".equals(type);
        return (income ? INCOME : EXPENSE).entrySet().stream().filter(e -> e.getValue().matcher(text).find()).map(Map.Entry::getKey)
                .findFirst().orElse(income ? "Other Income" : "Other Expenses");
    }
}
