package com.abhijeet.loan_approval_api.service;

final class Amounts {

    private static final double MAX = 100_000_000;

    private Amounts() {
    }

    static void require(Double amount, String name) {
        if (amount == null || !Double.isFinite(amount) || amount <= 0 || amount > MAX) {
            throw new IllegalArgumentException(name + " must be greater than 0 and at most 100000000");
        }
    }

    static void requireText(String value, String name) {
        if (value == null || value.isBlank() || value.length() > 255) {
            throw new IllegalArgumentException(name + " is required and must be at most 255 characters");
        }
    }
}
