package com.orderflow.dao;

import com.orderflow.model.Order;
import com.orderflow.model.OrderItemRequest;
import com.orderflow.model.OrderStatus;
import com.orderflow.model.OrderSummary;

import java.util.List;
import java.util.Optional;

public interface OrderDao {
    Order placeOrder(int customerId, List<OrderItemRequest> items);

    Order cancelOrder(int orderId);

    Order updateStatus(int orderId, OrderStatus newStatus);

    Optional<Order> findById(int orderId);

    List<OrderSummary> findAllSummaries();
}
