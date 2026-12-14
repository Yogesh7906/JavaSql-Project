package com.orderflow.model;

import java.math.BigDecimal;

public record Product(
        int productId,
        String sku,
        String name,
        int categoryId,
        String categoryName,
        BigDecimal unitPrice,
        int stockQty,
        int reorderLevel,
        boolean active
) {
    public boolean isLowStock() {
        return stockQty <= reorderLevel;
    }

    public BigDecimal inventoryValue() {
        return unitPrice.multiply(BigDecimal.valueOf(stockQty));
    }
}
