package com.orderflow.model;

import java.math.BigDecimal;

public record CategoryPerformance(
        String categoryName,
        int orderCount,
        int unitsSold,
        BigDecimal grossRevenue,
        BigDecimal revenueSharePct
) {}
