package com.orderflow.service;

import com.orderflow.dao.ProductDao;
import com.orderflow.exception.EntityNotFoundException;
import com.orderflow.model.Category;
import com.orderflow.model.Product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Business logic for catalog browsing, stock valuation, and inventory replenishment.
 */
public class InventoryService {
    private final ProductDao productDao;

    public InventoryService(ProductDao productDao) {
        this.productDao = productDao;
    }

    public List<Product> listActiveCatalog() {
        return productDao.findAllActive();
    }

    public List<Category> listCategories() {
        return productDao.findAllCategories();
    }

    public Product getBySku(String sku) {
        return productDao.findBySku(sku)
                .orElseThrow(() -> new EntityNotFoundException("Product not found for SKU: " + sku));
    }

    public Product addProduct(String sku, String name, int categoryId, BigDecimal unitPrice, int stockQty, int reorderLevel) {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU cannot be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Product name cannot be blank");
        }
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Unit price must be greater than zero");
        }
        if (stockQty < 0 || reorderLevel < 0) {
            throw new IllegalArgumentException("Stock and reorder level cannot be negative");
        }
        return productDao.insert(sku.trim().toUpperCase(), name.trim(), categoryId, unitPrice, stockQty, reorderLevel);
    }

    public Product restockProduct(String sku, int addedQuantity) {
        if (addedQuantity <= 0) {
            throw new IllegalArgumentException("Restock quantity must be positive");
        }
        return productDao.restockBySku(sku.trim().toUpperCase(), addedQuantity);
    }

    /**
     * Computes total capital tied up in active inventory using Java Streams.
     */
    public BigDecimal calculateTotalInventoryValuation() {
        return productDao.findAllActive().stream()
                .map(Product::inventoryValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Groups inventory valuation by category name using Streams Collectors.
     */
    public Map<String, BigDecimal> calculateInventoryValueByCategory() {
        return productDao.findAllActive().stream()
                .collect(Collectors.groupingBy(
                        Product::categoryName,
                        Collectors.mapping(
                                Product::inventoryValue,
                                Collectors.reducing(BigDecimal.ZERO, BigDecimal::add)
                        )
                ));
    }
}
