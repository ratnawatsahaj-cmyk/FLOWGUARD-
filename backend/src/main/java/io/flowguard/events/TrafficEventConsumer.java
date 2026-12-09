package io.flowguard.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "flowguard.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TrafficEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TrafficEventConsumer.class);
    private final TrafficEventProcessor processor;

    public TrafficEventConsumer(TrafficEventProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(topics = "${flowguard.kafka.topic-traffic}", groupId = "flowguard-analytics-group")
    public void onTrafficEvent(TrafficEventMessage event) {
        log.debug("Consumed Kafka traffic event requestId={} endpoint={} decision={}",
                event.requestId(), event.endpoint(), event.decision());
        processor.processEvent(event);
    }
}
