package com.abhijeet.loan_approval_api.service;

import java.math.BigDecimal;

final class Amounts {

    private static final BigDecimal MAX = BigDecimal.valueOf(100_000_000);

    private Amounts() {
    }

    static void require(BigDecimal amount, String name) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX) > 0
                || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(
                name + " must be greater than 0, at most 100000000, with up to 2 decimals");
        }
    }

    static void requireText(String value, String name) {
        if (value == null || value.isBlank() || value.length() > 255) {
            throw new IllegalArgumentException(name + " is required and must be at most 255 characters");
        }
    }
}
