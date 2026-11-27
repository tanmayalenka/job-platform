package com.example.jobplatform.service4;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootApplication(scanBasePackages = {
        "com.example.jobplatform.service4",
        "com.example.jobplatform.common"})
public class Service4Application {
    public static void main(String[] args) {
        new SpringApplicationBuilder(Service4Application.class)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}