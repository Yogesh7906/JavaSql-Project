package com.orderflow.dao;

import com.orderflow.model.Customer;
import com.orderflow.model.CustomerTier;

import java.util.List;
import java.util.Optional;

public interface CustomerDao {
    List<Customer> findAll();

    Optional<Customer> findById(int customerId);

    Optional<Customer> findByEmail(String email);

    Customer insert(String fullName, String email, String city, CustomerTier tier);
}
