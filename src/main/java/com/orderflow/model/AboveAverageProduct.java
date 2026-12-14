package com.orderflow.model;

import java.math.BigDecimal;

public record AboveAverageProduct(
        String sku,
        String productName,
        String categoryName,
        BigDecimal unitPrice,
        BigDecimal categoryAvgPrice
) {}
