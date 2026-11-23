package com.ds03.matching.config;

import org.aopalliance.aop.Advice;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

@Configuration
public class RabbitMqConfig {
 @Bean TopicExchange domainEventsExchange(@Value("${app.messaging.exchange}") String n){return new TopicExchange(n,true,false);}
 @Bean DirectExchange deadLetterExchange(){return new DirectExchange("ds03.dlx",true,false);}
 @Bean Queue tripRequestedQueue(){return QueueBuilder.durable("matching.trip-requested.v2").deadLetterExchange("ds03.dlx").deadLetterRoutingKey("matching.trip-requested.dlq").build();}
 @Bean Queue matchingDeadLetterQueue(){return QueueBuilder.durable("matching.trip-requested.dlq").build();}
 @Bean Binding tripRequestedBinding(Queue tripRequestedQueue,TopicExchange domainEventsExchange){return BindingBuilder.bind(tripRequestedQueue).to(domainEventsExchange).with("trip.requested");}
 @Bean Binding matchingDlqBinding(Queue matchingDeadLetterQueue,DirectExchange deadLetterExchange){return BindingBuilder.bind(matchingDeadLetterQueue).to(deadLetterExchange).with("matching.trip-requested.dlq");}
 @Bean MessageConverter jsonMessageConverter(){return new Jackson2JsonMessageConverter();}
 @Bean Advice retryInterceptor(){return RetryInterceptorBuilder.stateless().maxAttempts(3).backOffOptions(1000,2.0,5000).recoverer(new RejectAndDontRequeueRecoverer()).build();}
 @Bean SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connectionFactory,MessageConverter jsonMessageConverter,Advice retryInterceptor){SimpleRabbitListenerContainerFactory factory=new SimpleRabbitListenerContainerFactory();factory.setConnectionFactory(connectionFactory);factory.setMessageConverter(jsonMessageConverter);factory.setAdviceChain(retryInterceptor);factory.setDefaultRequeueRejected(false);return factory;}
}
