package com.plantswap;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling // deal expiry/auto-complete (DealJobs)
public class PlantSwapApplication {

    public static void main(String[] args) {
        // EC45: JVM runs in UTC; display timezone (Asia/Dhaka) is a frontend concern.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(PlantSwapApplication.class, args);
    }
}
