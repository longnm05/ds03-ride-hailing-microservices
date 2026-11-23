package com.ds03.matching.matching;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

@Service
public class TripRequestedListener {
    private static final Logger log = LoggerFactory.getLogger(TripRequestedListener.class);
    private final MatchRepository repository;
    private final RestTemplate http;
    private final String driverUrl;
    private final String tripUrl;
    private final String internalKey;

    public TripRequestedListener(MatchRepository repository,
            @Value("${app.driver-service.url}") String driverUrl,
            @Value("${app.trip-service.url}") String tripUrl,
            @Value("${app.internal-service.key}") String internalKey) {
        this.repository = repository;
        this.driverUrl = driverUrl;
        this.tripUrl = tripUrl;
        this.internalKey = internalKey;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        this.http = new RestTemplate(factory);
    }

    @RabbitListener(queues = "matching.trip-requested.v2")
    @Transactional
    public void onTripRequested(Map<String, Object> event) {
        UUID eventId = UUID.fromString((String) event.get("eventId"));
        if (repository.existsByEventId(eventId)) {
            log.info("event=trip.requested eventId={} result=duplicate_ignored", eventId);
            return;
        }

        UUID tripId = UUID.fromString((String) event.get("tripId"));
        double pickupLatitude = ((Number) event.get("pickupLatitude")).doubleValue();
        double pickupLongitude = ((Number) event.get("pickupLongitude")).doubleValue();
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Correlation-Id", (String) event.get("correlationId"));
        headers.set("X-Internal-Service-Key", internalKey);
        Object[] available = http.exchange(driverUrl + "/api/v1/drivers/available", HttpMethod.GET,
                new HttpEntity<>(headers), Object[].class).getBody();
        if (available == null || available.length == 0) {
            http.exchange(tripUrl + "/api/v1/trips/" + tripId + "/no-driver", HttpMethod.PUT,
                    new HttpEntity<>(headers), Object.class);
            log.info("event=trip.requested tripId={} correlationId={} result=no_driver", tripId, event.get("correlationId"));
            return;
        }

        var candidates = Arrays.stream(available)
                .map(value -> (Map<?, ?>) value)
                .sorted(Comparator.comparingDouble(driver -> distance(pickupLatitude, pickupLongitude,
                        ((Number) driver.get("latitude")).doubleValue(),
                        ((Number) driver.get("longitude")).doubleValue())))
                .toList();
        for (Map<?, ?> driver : candidates) {
            UUID driverId = UUID.fromString((String) driver.get("id"));
            try {
                http.exchange(driverUrl + "/api/v1/drivers/" + driverId + "/reserve", HttpMethod.POST,
                        new HttpEntity<>(headers), Object.class);
            } catch (RestClientResponseException ex) {
                if (ex.getStatusCode().value() == 409) continue;
                throw ex;
            }
            try {
                http.exchange(tripUrl + "/api/v1/trips/" + tripId + "/driver-assignment", HttpMethod.PUT,
                        new HttpEntity<>(Map.of("driverId", driverId), headers), Object.class);
                repository.save(new MatchAssignment(tripId, driverId, eventId));
                log.info("event=trip.requested tripId={} driverId={} correlationId={} result=assigned",
                        tripId, driverId, event.get("correlationId"));
                return;
            } catch (RuntimeException ex) {
                try {
                    http.exchange(driverUrl + "/api/v1/drivers/" + driverId + "/release", HttpMethod.POST,
                            new HttpEntity<>(headers), Object.class);
                } catch (RestClientException ignored) { }
                throw ex;
            }
        }
        http.exchange(tripUrl + "/api/v1/trips/" + tripId + "/no-driver", HttpMethod.PUT,
                new HttpEntity<>(headers), Object.class);
        log.info("event=trip.requested tripId={} correlationId={} result=no_driver_after_conflict",
                tripId, event.get("correlationId"));
    }

    private double distance(double lat1, double lon1, double lat2, double lon2) {
        double lat = Math.toRadians(lat2 - lat1);
        double lon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(lat / 2) * Math.sin(lat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lon / 2) * Math.sin(lon / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
