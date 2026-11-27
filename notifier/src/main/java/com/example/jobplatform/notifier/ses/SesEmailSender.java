package com.example.jobplatform.notifier.ses;

import com.example.jobplatform.notifier.model.EmailContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.ses.SesClient;
import software.amazon.awssdk.services.ses.model.*;

import java.util.List;

@Component
public class SesEmailSender {

    private static final Logger log = LoggerFactory.getLogger(SesEmailSender.class);

    private final SesClient ses;
    private final String fromAddress;

    public SesEmailSender(SesClient ses,
                          @Value("${aws.ses.from-address}") String fromAddress) {
        this.ses = ses;
        this.fromAddress = fromAddress;
    }

    public String send(List<String> toAddresses, EmailContent content) {
        if (toAddresses == null || toAddresses.isEmpty()) {
            throw new IllegalArgumentException("No recipient addresses");
        }

        SendEmailRequest req = SendEmailRequest.builder()
                .source(fromAddress)
                .destination(Destination.builder().toAddresses(toAddresses).build())
                .message(Message.builder()
                        .subject(Content.builder()
                                .data(content.subject())
                                .charset("UTF-8")
                                .build())
                        .body(Body.builder()
                                .text(Content.builder()
                                        .data(content.textBody())
                                        .charset("UTF-8")
                                        .build())
                                .html(Content.builder()
                                        .data(content.htmlBody())
                                        .charset("UTF-8")
                                        .build())
                                .build())
                        .build())
                .build();

        SendEmailResponse resp = ses.sendEmail(req);
        log.info("Email sent: messageId={} subject='{}' recipients={}",
                resp.messageId(), content.subject(), toAddresses);
        return resp.messageId();
    }
}