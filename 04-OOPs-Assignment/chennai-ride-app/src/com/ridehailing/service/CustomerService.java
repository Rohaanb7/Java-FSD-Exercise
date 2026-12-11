package com.ridehailing.service;

import com.ridehailing.model.user.Customer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class CustomerService {
    private final Map<String, Customer> customers = new LinkedHashMap<>();

    public Customer register(Customer customer) {
        Objects.requireNonNull(customer, "Customer cannot be null");
        customers.put(customer.getId(), customer);
        return customer;
    }

    public Customer findById(String id) {
        return customers.get(id);
    }

    public List<Customer> findAll() {
        return new ArrayList<>(customers.values());
    }
}
