package com.orderflow.model;

public record OrderItemRequest(
        String sku,
        int quantity
) {}
