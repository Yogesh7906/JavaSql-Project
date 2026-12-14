package com.orderflow.dao;

import com.orderflow.model.AboveAverageProduct;
import com.orderflow.model.CategoryPerformance;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerLifetimeValue;
import com.orderflow.model.LowStockAlert;
import com.orderflow.model.MonthlyRevenue;

import java.util.List;

public interface AnalyticsDao {
    List<CategoryPerformance> getCategoryPerformance();

    List<CustomerLifetimeValue> getCustomerLifetimeValues();

    List<LowStockAlert> getLowStockAlerts();

    List<MonthlyRevenue> getMonthlyRevenueTrend();

    List<AboveAverageProduct> getProductsAboveCategoryAverage();

    List<Customer> getInactiveCustomers();
}
