package com.ds03.matching.matching;
import jakarta.persistence.*; import java.time.*; import java.util.*;
@Entity @Table(name="match_assignments",uniqueConstraints={@UniqueConstraint(columnNames="tripId"),@UniqueConstraint(columnNames="eventId")}) public class MatchAssignment {
 @Id @GeneratedValue private UUID id; @Column(nullable=false) private UUID tripId; @Column(nullable=false) private UUID driverId; @Column(nullable=false) private UUID eventId; @Column(nullable=false) private Instant createdAt=Instant.now(); protected MatchAssignment(){} public MatchAssignment(UUID tripId,UUID driverId,UUID eventId){this.tripId=tripId;this.driverId=driverId;this.eventId=eventId;}
}
