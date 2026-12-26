package com.clearledger.repository;

import com.clearledger.entity.Customer;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    Optional<Customer> findByUserId(Long userId);
    Optional<Customer> findByUserEmailIgnoreCase(String email);
    Optional<Customer> findByCustomerCode(String customerCode);
}
