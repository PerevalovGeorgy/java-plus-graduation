package ru.practicum.stats.collector.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.LongSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.kafka.serializer.GeneralAvroSerializer;

import java.util.Map;

@Configuration
public class KafkaProducerConfiguration {

    @Bean
    public ProducerFactory<Long, UserActionAvro> userActionProducerFactory(KafkaProperties kafkaProperties) {
        Map<String, Object> properties = kafkaProperties.buildProducerProperties();
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, LongSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, GeneralAvroSerializer.class);
        properties.put(ProducerConfig.ACKS_CONFIG, "all");
        return new DefaultKafkaProducerFactory<>(properties);
    }

    @Bean
    public KafkaTemplate<Long, UserActionAvro> userActionKafkaTemplate(
            ProducerFactory<Long, UserActionAvro> userActionProducerFactory) {
        return new KafkaTemplate<>(userActionProducerFactory);
    }

    @Bean
    public NewTopic userActionsTopic() {
        return TopicBuilder.name(StatsTopics.USER_ACTIONS)
                .partitions(1)
                .replicas(1)
                .build();
    }
}

