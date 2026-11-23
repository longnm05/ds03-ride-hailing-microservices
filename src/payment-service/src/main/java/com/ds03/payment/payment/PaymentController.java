package com.ds03.payment;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
    private final PaymentRepository repository;
    private final RabbitTemplate rabbit;
    private final String exchange;
    private final String internalKey;

    public PaymentController(PaymentRepository repository, RabbitTemplate rabbit,
            @Value("${app.messaging.exchange}") String exchange,
            @Value("${INTERNAL_SERVICE_KEY:ds03_internal_key_change_before_demo}") String internalKey) {
        this.repository = repository;
        this.rabbit = rabbit;
        this.exchange = exchange;
        this.internalKey = internalKey;
    }

    @PostMapping("/charge")
    public ResponseEntity<PaymentResponse> charge(@Valid @RequestBody ChargeRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId,
            @RequestHeader(value = "X-Internal-Service-Key", required = false) String suppliedKey) {
        if (!internalKey.equals(suppliedKey)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ Trip Service được tạo thanh toán");
        }
        Payment payment = repository.findByTripId(request.tripId()).orElseGet(() -> {
            Payment created = repository.save(new Payment(request.tripId(), request.amount(),
                    request.simulateFailure() ? PaymentStatus.FAILED : PaymentStatus.SUCCEEDED));
            rabbit.convertAndSend(exchange, created.getStatus() == PaymentStatus.SUCCEEDED
                    ? "payment.succeeded" : "payment.failed", Map.of(
                    "eventId", UUID.randomUUID().toString(),
                    "correlationId", correlationId == null || correlationId.isBlank()
                            ? UUID.randomUUID().toString() : correlationId,
                    "tripId", created.getTripId().toString(),
                    "amount", created.getAmount()));
            return created;
        });
        log.info("event=payment.charge tripId={} correlationId={} result={}",
                request.tripId(), correlationId, payment.getStatus());
        return ResponseEntity.status(HttpStatus.CREATED).body(PaymentResponse.from(payment));
    }
}
