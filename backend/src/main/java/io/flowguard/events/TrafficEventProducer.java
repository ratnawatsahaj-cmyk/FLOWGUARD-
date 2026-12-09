package io.flowguard.events;

import io.flowguard.config.FlowguardProperties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class TrafficEventProducer {

    private static final Logger log = LoggerFactory.getLogger(TrafficEventProducer.class);

    private final KafkaTemplate<String, TrafficEventMessage> kafkaTemplate;
    private final TrafficEventProcessor fallbackProcessor;
    private final FlowguardProperties properties;
    private final AtomicBoolean kafkaHealthy = new AtomicBoolean(false);

    public TrafficEventProducer(
            KafkaTemplate<String, TrafficEventMessage> kafkaTemplate,
            TrafficEventProcessor fallbackProcessor,
            FlowguardProperties properties) {
        this.kafkaTemplate = kafkaTemplate;
        this.fallbackProcessor = fallbackProcessor;
        this.properties = properties;
    }

    @Async
    public CompletableFuture<Void> publish(TrafficEventMessage event) {
        if (!properties.getKafka().isEnabled()) {
            kafkaHealthy.set(false);
            fallbackProcessor.processEvent(event);
            return CompletableFuture.completedFuture(null);
        }

        return kafkaTemplate.send(properties.getKafka().getTopicTraffic(), event.endpoint(), event)
                .handle((result, ex) -> {
                    if (ex != null) {
                        kafkaHealthy.set(false);
                        log.warn("Kafka publish failed for requestId={} ({}); invoking explicit async fallback",
                                event.requestId(), ex.getMessage());
                        fallbackProcessor.processEvent(event);
                    } else {
                        kafkaHealthy.set(true);
                    }
                    return null;
                });
    }

    public boolean isKafkaHealthy() {
        return properties.getKafka().isEnabled() && kafkaHealthy.get();
    }
}
