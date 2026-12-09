package io.flowguard;

import io.flowguard.config.FlowguardProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableConfigurationProperties(FlowguardProperties.class)
@EnableScheduling
@EnableAsync
public class FlowguardApplication {
    public static void main(String[] args) {
        SpringApplication.run(FlowguardApplication.class, args);
    }
}
