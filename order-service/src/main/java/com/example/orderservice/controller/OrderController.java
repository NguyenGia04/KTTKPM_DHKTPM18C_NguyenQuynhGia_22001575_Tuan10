package com.example.orderservice.controller;

import com.example.orderservice.entity.Order;
import com.example.orderservice.entity.OrderItem;
import com.example.orderservice.repository.OrderRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/orders")
@CrossOrigin(origins = "*")
public class OrderController {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private RestTemplate restTemplate;

    @Value("${user.service.url:http://localhost:8081}")
    private String userServiceUrl;

    @Value("${food.service.url:http://localhost:8082}")
    private String foodServiceUrl;

    @PostMapping
    @CircuitBreaker(name = "userService", fallbackMethod = "createOrderFallback")
    @Retry(name = "userService")
    @RateLimiter(name = "userService")
    public ResponseEntity<?> createOrder(@RequestBody Order order) {
        // 1. Validate User
        restTemplate.getForEntity(userServiceUrl + "/users/" + order.getUserId(), Object.class);

        // 2. Fetch Food Info & Calculate Total
        double total = 0;
        for (OrderItem item : order.getItems()) {
            Map<String, Object> food = fetchFoodWithResilience(item.getFoodId());
            if (food != null) {
                double price = (double) food.get("price");
                item.setPrice(price);
                total += price * item.getQuantity();
            }
        }

        order.setTotalAmount(total);
        order.setStatus("PENDING");
        return ResponseEntity.ok(orderRepository.save(order));
    }

    @CircuitBreaker(name = "foodService")
    @TimeLimiter(name = "foodService")
    private Map<String, Object> fetchFoodWithResilience(Long foodId) {
        // For TimeLimiter to work properly in a simple way without CompletableFuture in signature, 
        // we usually use it on a service layer. But here we'll simulate the call.
        return restTemplate.getForObject(foodServiceUrl + "/foods/" + foodId, Map.class);
    }

    public ResponseEntity<?> createOrderFallback(Order order, Throwable t) {
        return ResponseEntity.status(503).body("User Service or Food Service is currently unavailable. Please try again later. Error: " + t.getMessage());
    }

    @GetMapping
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    @GetMapping("/user/{userId}")
    public List<Order> getOrdersByUserId(@PathVariable Long userId) {
        return orderRepository.findByUserId(userId);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Order> getOrderById(@PathVariable Long id) {
        return orderRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Order> updateStatus(@PathVariable Long id, @RequestBody Map<String, String> statusMap) {
        return orderRepository.findById(id).map(order -> {
            order.setStatus(statusMap.get("status"));
            return ResponseEntity.ok(orderRepository.save(order));
        }).orElse(ResponseEntity.notFound().build());
    }
}
