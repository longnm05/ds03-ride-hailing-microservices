package com.ds03.notification.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationListener {
 private static final Logger log=LoggerFactory.getLogger(NotificationListener.class);
 private final NotificationRepository repo; private final ObjectMapper mapper;
 public NotificationListener(NotificationRepository repo,ObjectMapper mapper){this.repo=repo;this.mapper=mapper;}
 @RabbitListener(queues="notification.lifecycle-events") @Transactional public void onEvent(Map<String,Object> event,@Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String eventType) throws JsonProcessingException {UUID eventId=UUID.fromString((String)event.get("eventId"));if(repo.existsByEventId(eventId)){log.info("event={} eventId={} result=duplicate_ignored",eventType,eventId);return;}String correlationId=(String)event.get("correlationId");repo.save(new Notification(eventId,eventType,correlationId,mapper.writeValueAsString(event)));log.info("event={} eventId={} correlationId={} result=stored",eventType,eventId,correlationId);}
}
