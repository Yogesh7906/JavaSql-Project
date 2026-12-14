package com.orderflow.model;

import java.math.BigDecimal;

public record CustomerLifetimeValue(
        int customerId,
        String fullName,
        String email,
        String city,
        CustomerTier tier,
        int activeOrders,
        BigDecimal lifetimeSpend,
        BigDecimal avgOrderValue,
        int spendRank
) {}
