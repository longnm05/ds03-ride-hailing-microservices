package com.ds03.driver.driver;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface DriverRepository extends JpaRepository<Driver, UUID> {
    List<Driver> findByStatus(DriverStatus status);
    boolean existsByUserId(UUID userId);
    Optional<Driver> findByUserId(UUID userId);
}
