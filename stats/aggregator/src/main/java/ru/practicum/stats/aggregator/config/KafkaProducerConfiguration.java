package ru.practicum.stats.aggregator.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.kafka.serializer.GeneralAvroSerializer;

import java.util.Map;

@Configuration
public class KafkaProducerConfiguration {

    @Bean
    public ProducerFactory<Void, EventSimilarityAvro> eventSimilarityProducerFactory(KafkaProperties kafkaProperties) {
        Map<String, Object> properties = kafkaProperties.buildProducerProperties();
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, GeneralAvroSerializer.class);
        properties.put(ProducerConfig.ACKS_CONFIG, "all");
        properties.put(ProducerConfig.LINGER_MS_CONFIG, 0);
        return new DefaultKafkaProducerFactory<>(properties);
    }

    @Bean
    public KafkaTemplate<Void, EventSimilarityAvro> eventSimilarityKafkaTemplate(
            ProducerFactory<Void, EventSimilarityAvro> eventSimilarityProducerFactory) {
        return new KafkaTemplate<>(eventSimilarityProducerFactory);
    }

    @Bean
    public NewTopic eventsSimilarityTopic() {
        return TopicBuilder.name(StatsTopics.EVENTS_SIMILARITY)
                .partitions(1)
                .replicas(1)
                .build();
    }
}

