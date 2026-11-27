package com.example.jobplatform.notifier;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.example.jobplatform.notifier.model.NotificationEvent;
import com.example.jobplatform.notifier.service.NotifierService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContext;

import java.util.Map;

public class NotifierLambdaHandler implements RequestHandler<NotificationEvent, Map<String, String>> {

    private static final Logger log = LoggerFactory.getLogger(NotifierLambdaHandler.class);

    private static final ApplicationContext CTX = new SpringApplicationBuilder(NotifierApplication.class)
            .web(WebApplicationType.NONE)
            .run();
    private static final NotifierService SERVICE = CTX.getBean(NotifierService.class);

    @Override
    public Map<String, String> handleRequest(NotificationEvent event, Context context) {
        log.info("Notifier invoked: executionId={} type={}",
                event != null ? event.getExecutionId() : null,
                event != null ? event.getNotificationType() : null);

        String messageId = SERVICE.notify(event);
        return Map.of("status", "SENT", "messageId", messageId);
    }
}