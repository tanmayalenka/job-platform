package com.example.jobplatform.notifier;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootApplication(scanBasePackages = {
        "com.example.jobplatform.notifier",
        "com.example.jobplatform.common"})
public class NotifierApplication {
    public static void main(String[] args) {
        new SpringApplicationBuilder(NotifierApplication.class)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}