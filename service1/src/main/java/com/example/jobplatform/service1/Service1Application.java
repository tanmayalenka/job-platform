package com.example.jobplatform.service1;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootApplication(scanBasePackages = {
        "com.example.jobplatform.service1",
        "com.example.jobplatform.common"})
public class Service1Application {

    public static void main(String[] args) {
        new SpringApplicationBuilder(Service1Application.class)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}