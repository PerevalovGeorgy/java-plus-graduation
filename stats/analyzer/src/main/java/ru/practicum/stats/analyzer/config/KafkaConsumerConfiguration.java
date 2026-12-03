package ru.practicum.stats.analyzer.config;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.LongDeserializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.kafka.deserializer.EventSimilarityDeserializer;
import ru.practicum.kafka.deserializer.UserActionDeserializer;

import java.util.Map;

@Configuration
public class KafkaConsumerConfiguration {

    private static final String GROUP_ID = "analyzer";
    private static final int MAX_POLL_RECORDS = 200;

    @Bean
    public ConsumerFactory<Long, UserActionAvro> userActionConsumerFactory(KafkaProperties kafkaProperties) {
        return new DefaultKafkaConsumerFactory<>(consumerProperties(kafkaProperties, UserActionDeserializer.class));
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<Long, UserActionAvro> userActionListenerContainerFactory(
            ConsumerFactory<Long, UserActionAvro> userActionConsumerFactory) {
        return listenerContainerFactory(userActionConsumerFactory);
    }

    @Bean
    public ConsumerFactory<Long, EventSimilarityAvro> eventSimilarityConsumerFactory(KafkaProperties kafkaProperties) {
        return new DefaultKafkaConsumerFactory<>(
                consumerProperties(kafkaProperties, EventSimilarityDeserializer.class));
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<Long, EventSimilarityAvro> eventSimilarityListenerContainerFactory(
            ConsumerFactory<Long, EventSimilarityAvro> eventSimilarityConsumerFactory) {
        return listenerContainerFactory(eventSimilarityConsumerFactory);
    }

    private static Map<String, Object> consumerProperties(KafkaProperties kafkaProperties,
                                                          Class<?> valueDeserializer) {
        Map<String, Object> properties = kafkaProperties.buildConsumerProperties();
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, LongDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, valueDeserializer);
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, GROUP_ID);
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        properties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, MAX_POLL_RECORDS);
        return properties;
    }

    private static <K, V> ConcurrentKafkaListenerContainerFactory<K, V> listenerContainerFactory(
            ConsumerFactory<K, V> consumerFactory) {
        ConcurrentKafkaListenerContainerFactory<K, V> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }
}
