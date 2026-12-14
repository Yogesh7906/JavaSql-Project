package com.orderflow.model;

public record LowStockAlert(
        int productId,
        String sku,
        String productName,
        String categoryName,
        int stockQty,
        int reorderLevel,
        String alertStatus,
        int recommendedRestockQty
) {}
