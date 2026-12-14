package com.orderflow.exception;

/**
 * Thrown when an order attempts to purchase more units than currently available in stock.
 */
public class InsufficientStockException extends RuntimeException {
    private final String sku;
    private final int requestedQty;
    private final int availableQty;

    public InsufficientStockException(String sku, int requestedQty, int availableQty) {
        super(String.format(
                "Insufficient stock for SKU %s: requested %d, available %d",
                sku, requestedQty, availableQty));
        this.sku = sku;
        this.requestedQty = requestedQty;
        this.availableQty = availableQty;
    }

    public String getSku() {
        return sku;
    }

    public int getRequestedQty() {
        return requestedQty;
    }

    public int getAvailableQty() {
        return availableQty;
    }
}
