package com.orderflow.model;

import java.math.BigDecimal;

public record OrderItem(
        int orderItemId,
        int orderId,
        int productId,
        String productSku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal
) {}
