package com.example.jobplatform.service2;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootApplication(scanBasePackages = {
        "com.example.jobplatform.service2",
        "com.example.jobplatform.common"})
public class Service2Application {

    public static void main(String[] args) {
        new SpringApplicationBuilder(Service2Application.class)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}