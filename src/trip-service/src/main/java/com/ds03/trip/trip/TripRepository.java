package com.ds03.trip.trip;
import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface TripRepository extends JpaRepository<Trip,UUID>{ Optional<Trip> findByIdempotencyKey(String idempotencyKey); List<Trip> findByDriverIdAndStatusIn(UUID driverId,Collection<TripStatus> statuses); }
