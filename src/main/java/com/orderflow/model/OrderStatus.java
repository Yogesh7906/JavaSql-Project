package com.orderflow.model;

public enum OrderStatus {
    PLACED,
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean canCancel() {
        return this == PLACED || this == CONFIRMED || this == SHIPPED;
    }
}
