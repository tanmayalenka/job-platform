package com.example.jobplatform.trigger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {
        "com.example.jobplatform.trigger",
        "com.example.jobplatform.common"})
public class TriggerApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(TriggerApiApplication.class, args);
    }
}