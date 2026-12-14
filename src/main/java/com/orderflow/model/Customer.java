package com.orderflow.model;

import java.sql.Timestamp;

public record Customer(
        int customerId,
        String fullName,
        String email,
        String city,
        CustomerTier tier,
        Timestamp createdAt
) {}
