package com.example.jobplatform.service3;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootApplication(scanBasePackages = {
        "com.example.jobplatform.service3",
        "com.example.jobplatform.common"})
public class Service3Application {
    public static void main(String[] args) {
        new SpringApplicationBuilder(Service3Application.class)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}