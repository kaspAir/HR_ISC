package org.teampulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TeamPulseApplication {
    public static void main(String[] args) {
        SpringApplication.run(TeamPulseApplication.class, args);
    }
}
