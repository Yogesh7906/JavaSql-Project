package com.orderflow.model;

import java.math.BigDecimal;

public record MonthlyRevenue(
        String orderMonth,
        int orderCount,
        BigDecimal monthlyTotal,
        BigDecimal cumulativeRevenue
) {}
