package com.orderflow.service;

import com.orderflow.dao.AnalyticsDao;
import com.orderflow.model.AboveAverageProduct;
import com.orderflow.model.CategoryPerformance;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerLifetimeValue;
import com.orderflow.model.LowStockAlert;
import com.orderflow.model.MonthlyRevenue;

import java.math.BigDecimal;
import java.util.List;

/**
 * Coordinates analytical SQL queries and executive KPI summaries.
 */
public class ReportService {
    private final AnalyticsDao analyticsDao;

    public ReportService(AnalyticsDao analyticsDao) {
        this.analyticsDao = analyticsDao;
    }

    public List<CategoryPerformance> getCategoryPerformance() {
        return analyticsDao.getCategoryPerformance();
    }

    public List<CustomerLifetimeValue> getCustomerLifetimeValues() {
        return analyticsDao.getCustomerLifetimeValues();
    }

    public List<LowStockAlert> getLowStockAlerts() {
        return analyticsDao.getLowStockAlerts();
    }

    public List<MonthlyRevenue> getMonthlyRevenueTrend() {
        return analyticsDao.getMonthlyRevenueTrend();
    }

    public List<AboveAverageProduct> getProductsAboveCategoryAverage() {
        return analyticsDao.getProductsAboveCategoryAverage();
    }

    public List<Customer> getInactiveCustomers() {
        return analyticsDao.getInactiveCustomers();
    }

    public BigDecimal getTotalActiveRevenue() {
        return analyticsDao.getCategoryPerformance().stream()
                .map(CategoryPerformance::grossRevenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
