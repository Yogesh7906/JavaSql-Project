package com.orderflow.model;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

public record Order(
        int orderId,
        int customerId,
        String customerName,
        OrderStatus status,
        BigDecimal totalAmount,
        Timestamp orderedAt,
        List<OrderItem> items
) {}
