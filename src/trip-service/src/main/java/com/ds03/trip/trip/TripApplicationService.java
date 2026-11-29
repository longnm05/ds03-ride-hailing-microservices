package com.ds03.trip.trip;

import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TripApplicationService {
    private static final Logger log = LoggerFactory.getLogger(TripApplicationService.class);

    private final TripRepository repo;
    private final RabbitTemplate rabbit;
    private final String exchange;
    private final RestClient paymentClient;
    private final RestClient driverClient;
    private final String internalKey;

    public TripApplicationService(
            TripRepository repo,
            RabbitTemplate rabbit,
            @Value("${app.messaging.exchange}") String exchange,
            @Value("${app.services.payment-url}") String paymentUrl,
            @Value("${app.services.driver-url}") String driverUrl,
            @Value("${app.security.internal-key}") String internalKey) {
        this.repo = repo;
        this.rabbit = rabbit;
        this.exchange = exchange;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);

        this.paymentClient = RestClient.builder().baseUrl(paymentUrl).requestFactory(factory).build();
        this.driverClient = RestClient.builder().baseUrl(driverUrl).requestFactory(factory).build();
        this.internalKey = internalKey;
    }

    @Transactional
    public TripResponse create(CreateTripRequest r, String key, String correlationId) {
        return repo.findByIdempotencyKey(key)
                .map(t -> {
                    if (!t.getPassengerId().equals(r.passengerId())) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key đã được dùng cho hành khách khác");
                    }
                    return TripResponse.from(t);
                })
                .orElseGet(() -> {
                    PaymentMethod method = r.paymentMethod() == null ? PaymentMethod.PAY_LATER : r.paymentMethod();
                    Trip t = repo.save(new Trip(
                            r.passengerId(),
                            key,
                            r.pickupLatitude(),
                            r.pickupLongitude(),
                            r.destinationLatitude(),
                            r.destinationLongitude(),
                            calculateFare(r),
                            method));
                    String c = validCorrelation(correlationId);

                    if (method == PaymentMethod.PAY_NOW && !charge(t, false, c)) {
                        t.cancel("PAYMENT_FAILED");
                        Trip saved = repo.saveAndFlush(t);
                        afterCommit(() -> publish("trip.cancelled", c, Map.of(
                                "tripId", t.getId().toString(),
                                "passengerId", t.getPassengerId().toString(),
                                "reason", "PAYMENT_FAILED")));
                        return TripResponse.from(saved);
                    }

                    Map<String, Object> event = Map.of(
                            "tripId", t.getId().toString(),
                            "passengerId", t.getPassengerId().toString(),
                            "pickupLatitude", t.getPickupLatitude(),
                            "pickupLongitude", t.getPickupLongitude(),
                            "fare", t.getFare(),
                            "paymentMethod", method.name());

                    afterCommit(() -> {
                        if (method == PaymentMethod.PAY_NOW) {
                            publish("trip.payment.prepaid", c, Map.of(
                                    "tripId", t.getId().toString(),
                                    "passengerId", t.getPassengerId().toString(),
                                    "fare", t.getFare()));
                        }
                        publish("trip.requested", c, event);
                    });

                    return TripResponse.from(t);
                });
    }

    @Transactional(readOnly = true)
    public TripResponse get(UUID id) {
        return repo.findById(id)
                .map(TripResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến đi"));
    }

    @Transactional(readOnly = true)
    public List<TripResponse> activeForDriver(UUID driverId) {
        return repo.findByDriverIdAndStatusIn(driverId, List.of(TripStatus.DRIVER_ASSIGNED, TripStatus.DRIVER_ACCEPTED))
                .stream()
                .map(TripResponse::from)
                .toList();
    }

    @Transactional
    public TripResponse assignDriver(UUID id, UUID driverId) {
        Trip t = required(id);
        if (t.getStatus() != TripStatus.REQUESTED) {
            throw conflict("Chuyến đi không còn ở trạng thái chờ ghép");
        }
        t.assignDriver(driverId);
        Trip saved = repo.saveAndFlush(t);
        publish("trip.driver.assigned", UUID.randomUUID().toString(), Map.of(
                "tripId", id.toString(),
                "passengerId", t.getPassengerId().toString(),
                "driverId", driverId.toString(),
                "fare", t.getFare()));
        return TripResponse.from(saved);
    }

    @Transactional
    public TripResponse accept(UUID id) {
        Trip t = required(id);
        if (t.getStatus() != TripStatus.DRIVER_ASSIGNED) {
            throw conflict("Chuyến đi chưa được gán tài xế");
        }
        t.accept();
        Trip saved = repo.saveAndFlush(t);
        publish("trip.driver.accepted", UUID.randomUUID().toString(), eventTrip(t));
        return TripResponse.from(saved);
    }

    @Transactional
    public TripResponse reject(UUID id, String correlationId) {
        Trip t = required(id);
        if (t.getStatus() != TripStatus.DRIVER_ASSIGNED) {
            throw conflict("Chỉ có thể từ chối chuyến vừa được gán");
        }
        t.cancel("DRIVER_REJECTED");
        Trip saved = repo.saveAndFlush(t);
        releaseDriver(t.getDriverId(), correlationId);
        publish("trip.cancelled", correlationId, Map.of(
                "tripId", id.toString(),
                "passengerId", t.getPassengerId().toString(),
                "driverId", t.getDriverId().toString(),
                "reason", "DRIVER_REJECTED"));
        return TripResponse.from(saved);
    }

    @Transactional
    public TripResponse complete(UUID id, boolean simulatePaymentFailure, String correlationId) {
        Trip t = required(id);
        if (t.getStatus() != TripStatus.DRIVER_ACCEPTED) {
            throw conflict("Chuyến đi chưa được tài xế chấp nhận");
        }
        String c = validCorrelation(correlationId);
        if (t.getPaymentMethod() == PaymentMethod.PAY_LATER && !charge(t, simulatePaymentFailure, c)) {
            t.cancel("PAYMENT_FAILED");
            Trip saved = repo.saveAndFlush(t);
            releaseDriver(t.getDriverId(), c);
            publish("trip.cancelled", c, Map.of(
                    "tripId", id.toString(),
                    "passengerId", t.getPassengerId().toString(),
                    "driverId", t.getDriverId().toString(),
                    "reason", "PAYMENT_FAILED"));
            return TripResponse.from(saved);
        }
        t.complete();
        Trip saved = repo.saveAndFlush(t);
        releaseDriver(t.getDriverId(), c);
        publish("trip.completed", c, eventTrip(t));
        return TripResponse.from(saved);
    }

    @Transactional
    public TripResponse noDriver(UUID id, String correlationId) {
        Trip t = required(id);
        if (t.getStatus() != TripStatus.REQUESTED) {
            return TripResponse.from(t);
        }
        t.cancel("NO_DRIVER");
        Trip saved = repo.saveAndFlush(t);
        publish("trip.cancelled", correlationId, Map.of(
                "tripId", id.toString(),
                "passengerId", t.getPassengerId().toString(),
                "reason", "NO_DRIVER"));
        return TripResponse.from(saved);
    }

    private Trip required(UUID id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến đi"));
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private String validCorrelation(String c) {
        return c == null || c.isBlank() ? UUID.randomUUID().toString() : c;
    }

    private long calculateFare(CreateTripRequest r) {
        double lat = Math.toRadians(r.destinationLatitude() - r.pickupLatitude());
        double lng = Math.toRadians(r.destinationLongitude() - r.pickupLongitude());
        double a = Math.sin(lat / 2) * Math.sin(lat / 2)
                + Math.cos(Math.toRadians(r.pickupLatitude()))
                * Math.cos(Math.toRadians(r.destinationLatitude()))
                * Math.sin(lng / 2) * Math.sin(lng / 2);
        double km = 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.max(12000L, Math.round(12000 + km * 6000));
    }

    private Map<String, Object> eventTrip(Trip t) {
        return Map.of(
                "tripId", t.getId().toString(),
                "passengerId", t.getPassengerId().toString(),
                "driverId", t.getDriverId().toString(),
                "fare", t.getFare());
    }

    private void publish(String type, String correlation, Map<String, Object> values) {
        Map<String, Object> e = new HashMap<>(values);
        e.put("eventId", UUID.randomUUID().toString());
        e.put("correlationId", validCorrelation(correlation));
        rabbit.convertAndSend(exchange, type, e);
        log.info("event={} eventId={} correlationId={} result=published", type, e.get("eventId"), e.get("correlationId"));
    }

    private boolean charge(Trip t, boolean simulateFailure, String correlationId) {
        try {
            PaymentResult payment = paymentClient.post()
                    .uri("/api/v1/payments/charge")
                    .header("X-Correlation-Id", correlationId)
                    .header("X-Internal-Service-Key", internalKey)
                    .body(new ChargePaymentRequest(t.getId(), t.getFare(), simulateFailure))
                    .retrieve()
                    .body(PaymentResult.class);
            return payment != null && "SUCCEEDED".equals(payment.status());
        } catch (RestClientException ex) {
            log.warn("event=payment.charge tripId={} correlationId={} result=failed reason={}",
                    t.getId(), correlationId, ex.getMessage());
            return false;
        }
    }

    private void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private void releaseDriver(UUID driverId, String correlationId) {
        try {
            driverClient.post()
                    .uri("/api/v1/drivers/{id}/release", driverId)
                    .header("X-Correlation-Id", validCorrelation(correlationId))
                    .header("X-Internal-Service-Key", internalKey)
                    .retrieve()
                    .toBodilessEntity();
            log.info("event=driver.release driverId={} correlationId={} result=success", driverId, correlationId);
        } catch (RestClientException ex) {
            log.warn("event=driver.release driverId={} correlationId={} result=failed reason={}",
                    driverId, correlationId, ex.getMessage());
        }
    }

    private record ChargePaymentRequest(UUID tripId, long amount, boolean simulateFailure) {}
    private record PaymentResult(String status) {}
}
