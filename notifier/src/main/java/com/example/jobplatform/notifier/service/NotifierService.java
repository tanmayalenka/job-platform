package com.example.jobplatform.notifier.service;

import com.example.jobplatform.common.dynamodb.JobStatus;
import com.example.jobplatform.common.dynamodb.JobStatusRepository;
import com.example.jobplatform.notifier.model.EmailContent;
import com.example.jobplatform.notifier.model.NotificationEvent;
import com.example.jobplatform.notifier.model.ServiceSummary;
import com.example.jobplatform.notifier.ses.SesEmailSender;
import com.example.jobplatform.notifier.template.EmailTemplateRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class NotifierService {

    private static final Logger log = LoggerFactory.getLogger(NotifierService.class);

    private static final List<String> ALL_SERVICES =
            List.of("SERVICE_1", "SERVICE_2", "SERVICE_3", "SERVICE_4");

    private final JobStatusRepository statusRepo;
    private final EmailTemplateRenderer renderer;
    private final SesEmailSender emailSender;
    private final List<String> recipients;

    public NotifierService(JobStatusRepository statusRepo,
                           EmailTemplateRenderer renderer,
                           SesEmailSender emailSender,
                           @Value("${aws.ses.notify-address}") String recipientsCsv) {
        this.statusRepo = statusRepo;
        this.renderer = renderer;
        this.emailSender = emailSender;
        this.recipients = List.of(recipientsCsv.split(","))
                .stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public String notify(NotificationEvent event) {
        validate(event);

        List<ServiceSummary> summaries = buildSummaries(event);
        EmailContent content = renderer.render(event, summaries);

        log.info("Sending {} notification for executionId={} jobId={} recipients={}",
                event.getNotificationType(), event.getExecutionId(), event.getJobId(), recipients);

        return emailSender.send(recipients, content);
    }

    private List<ServiceSummary> buildSummaries(NotificationEvent event) {
        Map<String, JobStatus> byService = statusRepo
                .findAllByExecution(event.getExecutionId())
                .stream()
                .collect(Collectors.toMap(JobStatus::getServiceId, Function.identity(),
                        (a, b) -> a));

        List<String> requested = event.getServices() == null || event.getServices().isEmpty()
                ? ALL_SERVICES
                : event.getServices();

        List<ServiceSummary> summaries = new ArrayList<>();
        for (String svc : ALL_SERVICES) {
            JobStatus s = byService.get(svc);
            if (s == null) {
                String status = requested.contains(svc) ? "NOT_STARTED" : "NOT_SELECTED";
                summaries.add(new ServiceSummary(svc, status, null, null, null, null, null));
            } else {
                summaries.add(new ServiceSummary(
                        svc,
                        s.getStatus(),
                        s.getRecordsProcessed(),
                        s.getS3Url(),
                        s.getErrorMessage(),
                        s.getStartedAt(),
                        s.getCompletedAt()));
            }
        }
        summaries.sort(Comparator.comparing(ServiceSummary::serviceId));
        return summaries;
    }

    private void validate(NotificationEvent event) {
        if (event == null) throw new IllegalArgumentException("NotificationEvent is null");
        if (event.getExecutionId() == null || event.getExecutionId().isBlank())
            throw new IllegalArgumentException("executionId is required");
        if (event.getJobId() == null || event.getJobId().isBlank())
            throw new IllegalArgumentException("jobId is required");
        if (event.getNotificationType() == null
                || (!event.getNotificationType().equalsIgnoreCase("SUCCESS")
                && !event.getNotificationType().equalsIgnoreCase("FAILURE")))
            throw new IllegalArgumentException(
                    "notificationType must be SUCCESS or FAILURE");
    }
}