package com.orderflow.dao;

import com.orderflow.model.Category;
import com.orderflow.model.Product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProductDao {
    List<Product> findAllActive();

    Optional<Product> findBySku(String sku);

    List<Product> findByCategory(String categoryName);

    List<Category> findAllCategories();

    Product insert(String sku, String name, int categoryId, BigDecimal unitPrice, int stockQty, int reorderLevel);

    Product restockBySku(String sku, int addedQuantity);
}
