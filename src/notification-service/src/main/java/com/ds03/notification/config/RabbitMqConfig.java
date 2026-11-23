package com.ds03.notification.config;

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
 @Bean Queue lifecycleEventsQueue(){return QueueBuilder.durable("notification.lifecycle-events").deadLetterExchange("ds03.dlx").deadLetterRoutingKey("notification.lifecycle-events.dlq").build();}
 @Bean Queue notificationDeadLetterQueue(){return QueueBuilder.durable("notification.lifecycle-events.dlq").build();}
 @Bean Binding tripEventsBinding(Queue lifecycleEventsQueue,TopicExchange domainEventsExchange){return BindingBuilder.bind(lifecycleEventsQueue).to(domainEventsExchange).with("trip.#");}
 @Bean Binding paymentEventsBinding(Queue lifecycleEventsQueue,TopicExchange domainEventsExchange){return BindingBuilder.bind(lifecycleEventsQueue).to(domainEventsExchange).with("payment.*");}
 @Bean Binding driverEventsBinding(Queue lifecycleEventsQueue,TopicExchange domainEventsExchange){return BindingBuilder.bind(lifecycleEventsQueue).to(domainEventsExchange).with("driver.*");}
 @Bean Binding notificationDlqBinding(Queue notificationDeadLetterQueue,DirectExchange deadLetterExchange){return BindingBuilder.bind(notificationDeadLetterQueue).to(deadLetterExchange).with("notification.lifecycle-events.dlq");}
 @Bean MessageConverter jsonMessageConverter(){return new Jackson2JsonMessageConverter();}
 @Bean Advice retryInterceptor(){return RetryInterceptorBuilder.stateless().maxAttempts(3).backOffOptions(1000,2.0,5000).recoverer(new RejectAndDontRequeueRecoverer()).build();}
 @Bean SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory cf,MessageConverter converter,Advice retryInterceptor){SimpleRabbitListenerContainerFactory f=new SimpleRabbitListenerContainerFactory();f.setConnectionFactory(cf);f.setMessageConverter(converter);f.setAdviceChain(retryInterceptor);f.setDefaultRequeueRejected(false);return f;}
}

