package com.urbanlink.repository;

import com.urbanlink.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findBySessionIdOrderByCreatedAtDesc(String sessionId);

    List<Order> findByStatusOrderByCreatedAtDesc(Order.OrderStatus status);

    List<Order> findByPhoneNumberOrderByCreatedAtDesc(String phoneNumber);
}
