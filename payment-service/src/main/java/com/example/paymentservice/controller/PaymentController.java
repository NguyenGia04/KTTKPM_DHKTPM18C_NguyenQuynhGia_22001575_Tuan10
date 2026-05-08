package com.example.paymentservice.controller;

import com.example.paymentservice.dto.PaymentRequest;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/payments")
@CrossOrigin(origins = "*")
public class PaymentController {

    @Autowired
    private RestTemplate restTemplate;

    @Value("${order.service.url:http://localhost:8083}")
    private String orderServiceUrl;

    @PostMapping
    @CircuitBreaker(name = "orderService", fallbackMethod = "paymentFallback")
    @Retry(name = "orderService")
    @RateLimiter(name = "orderService")
    public ResponseEntity<?> processPayment(@RequestBody PaymentRequest request) {
        // 1. Simulate payment logic
        boolean paymentSuccess = true; 

        if (paymentSuccess) {
            // 2. Update Order Status
            Map<String, String> statusUpdate = new HashMap<>();
            statusUpdate.put("status", "PAID");
            
            restTemplate.exchange(
                orderServiceUrl + "/orders/" + request.getOrderId() + "/status",
                HttpMethod.PATCH,
                new HttpEntity<>(statusUpdate),
                Object.class
            );
            
            // 3. Send Notification (Log)
            System.out.println("NOTIFICATION: Đơn hàng #" + request.getOrderId() + " đã thanh toán thành công qua " + request.getMethod());
            
            return ResponseEntity.ok("Payment processed successfully");
        }

        return ResponseEntity.badRequest().body("Payment failed");
    }

    public ResponseEntity<?> paymentFallback(PaymentRequest request, Throwable t) {
        return ResponseEntity.status(503).body("Order Service is currently unavailable. Payment recorded but status update pending. Error: " + t.getMessage());
    }
}
