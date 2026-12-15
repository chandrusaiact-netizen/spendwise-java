package com.spendwise;

import com.spendwise.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(AppProperties.class)
public class SpendWiseApplication {
    public static void main(String[] args) {
        SpringApplication.run(SpendWiseApplication.class, args);
    }
}
