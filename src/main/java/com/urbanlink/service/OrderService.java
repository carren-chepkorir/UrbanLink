package com.urbanlink.service;

import com.urbanlink.model.Order;
import com.urbanlink.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final WhatsAppService whatsAppService;

    /**
     * Persists a new order and triggers WhatsApp notifications.
     */
    @Transactional
    public Order createOrder(Order order) {
        Order saved = orderRepository.save(order);
        log.info("Order #{} created for customer: {}", saved.getId(), saved.getCustomerName());

        // Notify agent
        whatsAppService.notifyAgentNewOrder(saved);

        // Notify customer (async-friendly — wrapped in try/catch inside service)
        whatsAppService.notifyCustomerConfirmation(saved);

        return saved;
    }

    public Optional<Order> findById(Long id) {
        return orderRepository.findById(id);
    }

    public List<Order> findBySession(String sessionId) {
        return orderRepository.findBySessionIdOrderByCreatedAtDesc(sessionId);
    }

    public List<Order> findPendingOrders() {
        return orderRepository.findByStatusOrderByCreatedAtDesc(Order.OrderStatus.PENDING);
    }

    @Transactional
    public Order updateStatus(Long orderId, Order.OrderStatus newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
        order.setStatus(newStatus);
        return orderRepository.save(order);
    }
}
