package com.ds03.notification.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="notifications",uniqueConstraints=@UniqueConstraint(name="uk_notification_event",columnNames="eventId"))
public class Notification {
 @Id @GeneratedValue private UUID id;
 @Column(nullable=false,unique=true) private UUID eventId;
 @Column(nullable=false) private String eventType;
 private String correlationId;
 @Column(nullable=false,columnDefinition="TEXT") private String payload;
 @Column(nullable=false) private Instant createdAt=Instant.now();
 protected Notification(){}
 public Notification(UUID eventId,String eventType,String correlationId,String payload){this.eventId=eventId;this.eventType=eventType;this.correlationId=correlationId;this.payload=payload;}
 public UUID getId(){return id;} public UUID getEventId(){return eventId;} public String getEventType(){return eventType;} public String getCorrelationId(){return correlationId;} public String getPayload(){return payload;} public Instant getCreatedAt(){return createdAt;}
}
