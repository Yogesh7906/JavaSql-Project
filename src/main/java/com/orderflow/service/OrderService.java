package com.orderflow.service;

import com.orderflow.dao.CustomerDao;
import com.orderflow.dao.OrderDao;
import com.orderflow.exception.EntityNotFoundException;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerTier;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItemRequest;
import com.orderflow.model.OrderStatus;
import com.orderflow.model.OrderSummary;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Orchestrates customer registration and transactional order lifecycle operations.
 */
public class OrderService {
    private final OrderDao orderDao;
    private final CustomerDao customerDao;

    public OrderService(OrderDao orderDao, CustomerDao customerDao) {
        this.orderDao = orderDao;
        this.customerDao = customerDao;
    }

    public List<Customer> listCustomers() {
        return customerDao.findAll();
    }

    public Customer registerCustomer(String fullName, String email, String city, CustomerTier tier) {
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Customer name cannot be blank");
        }
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("Valid email address is required");
        }
        if (city == null || city.isBlank()) {
            throw new IllegalArgumentException("City cannot be blank");
        }
        return customerDao.insert(fullName.trim(), email.trim().toLowerCase(), city.trim(), tier);
    }

    /**
     * Normalizes & merges duplicate SKUs in a single request before executing the ACID transaction.
     */
    public Order placeOrder(int customerId, List<OrderItemRequest> rawItems) {
        if (rawItems == null || rawItems.isEmpty()) {
            throw new IllegalArgumentException("Order requires at least one item");
        }

        Map<String, Integer> mergedQuantities = new LinkedHashMap<>();
        for (OrderItemRequest item : rawItems) {
            if (item.sku() == null || item.sku().isBlank()) {
                throw new IllegalArgumentException("SKU cannot be blank");
            }
            if (item.quantity() <= 0) {
                throw new IllegalArgumentException("Quantity must be positive for SKU: " + item.sku());
            }
            String normalizedSku = item.sku().trim().toUpperCase();
            mergedQuantities.merge(normalizedSku, item.quantity(), Integer::sum);
        }

        List<OrderItemRequest> normalizedItems = mergedQuantities.entrySet().stream()
                .map(e -> new OrderItemRequest(e.getKey(), e.getValue()))
                .toList();

        return orderDao.placeOrder(customerId, normalizedItems);
    }

    public Order cancelOrder(int orderId) {
        return orderDao.cancelOrder(orderId);
    }

    public Order updateOrderStatus(int orderId, OrderStatus newStatus) {
        return orderDao.updateStatus(orderId, newStatus);
    }

    public Order getOrderDetails(int orderId) {
        return orderDao.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: #" + orderId));
    }

    public List<OrderSummary> listOrderSummaries() {
        return orderDao.findAllSummaries();
    }
}
