package com.neongym;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NeonGymApplication {

    public static void main(String[] args) {
        SpringApplication.run(NeonGymApplication.class, args);
    }
}
