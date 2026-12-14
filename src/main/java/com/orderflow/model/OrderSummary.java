package com.orderflow.model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public record OrderSummary(
        int orderId,
        int customerId,
        String customerName,
        String customerCity,
        CustomerTier customerTier,
        OrderStatus status,
        int distinctItems,
        int totalUnits,
        BigDecimal totalAmount,
        Timestamp orderedAt
) {}
