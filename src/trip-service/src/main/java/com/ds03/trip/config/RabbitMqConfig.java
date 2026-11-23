package com.ds03.trip.config;
import org.springframework.amqp.core.TopicExchange; import org.springframework.amqp.rabbit.connection.ConnectionFactory; import org.springframework.amqp.rabbit.core.RabbitTemplate; import org.springframework.amqp.support.converter.*; import org.springframework.beans.factory.annotation.Value; import org.springframework.context.annotation.*;
@Configuration public class RabbitMqConfig {
 @Bean TopicExchange domainEventsExchange(@Value("${app.messaging.exchange}") String name){return new TopicExchange(name,true,false);}
 @Bean MessageConverter jsonMessageConverter(){return new Jackson2JsonMessageConverter();}
 @Bean RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,MessageConverter jsonMessageConverter){RabbitTemplate template=new RabbitTemplate(connectionFactory);template.setMessageConverter(jsonMessageConverter);return template;}
}
