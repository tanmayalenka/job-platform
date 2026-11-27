package com.example.jobplatform.notifier.template;

import com.example.jobplatform.notifier.model.EmailContent;
import com.example.jobplatform.notifier.model.NotificationEvent;
import com.example.jobplatform.notifier.model.ServiceSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
public class EmailTemplateRenderer {

    private final String consoleBaseUrl;

    public EmailTemplateRenderer(
            @Value("${aws.region:us-east-1}") String region,
            @Value("${aws.sfn.state-machine-arn:}") String stateMachineArn) {
        this.consoleBaseUrl = buildConsoleBaseUrl(region, stateMachineArn);
    }

    public EmailContent render(NotificationEvent event, List<ServiceSummary> services) {
        return event.isFailure()
                ? renderFailure(event, services)
                : renderSuccess(event, services);
    }

    // ---------- SUCCESS ----------

    private EmailContent renderSuccess(NotificationEvent event, List<ServiceSummary> services) {
        String subject = "[SUCCESS] Job " + event.getJobId() + " — " + event.getExecutionId();
        return new EmailContent(subject,
                textBody(event, services, false),
                htmlBody(event, services, false));
    }

    // ---------- FAILURE ----------

    private EmailContent renderFailure(NotificationEvent event, List<ServiceSummary> services) {
        String failedService = services.stream()
                .filter(s -> "FAILED".equals(s.status()))
                .map(ServiceSummary::serviceId)
                .findFirst()
                .orElse("UNKNOWN");

        String subject = "[FAILURE] Job " + event.getJobId() + " — " + failedService + " failed";
        return new EmailContent(subject,
                textBody(event, services, true),
                htmlBody(event, services, true));
    }

    // ---------- TEXT ----------

    private String textBody(NotificationEvent event, List<ServiceSummary> services, boolean failure) {
        StringBuilder sb = new StringBuilder();
        String statusWord = failure ? "FAILED" : "SUCCEEDED";

        sb.append("Job ").append(event.getJobId()).append(" ").append(statusWord).append(".\n\n");
        sb.append("Execution: ").append(event.getExecutionId()).append("\n");

        Timestamps ts = computeTimestamps(services);
        if (ts.start != null) sb.append("Started:   ").append(ts.start).append("\n");
        if (ts.end != null)   sb.append("Completed: ").append(ts.end).append("\n");
        if (ts.start != null && ts.end != null) {
            sb.append("Duration:  ").append(formatDuration(ts.start, ts.end)).append("\n");
        }

        if (failure) {
            sb.append("\nError:\n");
            sb.append("  Error: ").append(errorField(event, "Error")).append("\n");
            sb.append("  Cause: ").append(errorField(event, "Cause")).append("\n");
        }

        sb.append("\nPer-service summary:\n");
        for (ServiceSummary s : services) {
            sb.append("  - ").append(pad(s.serviceId(), 11))
                    .append(pad(s.status(), 13));
            if (s.recordsProcessed() != null) {
                sb.append(s.recordsProcessed()).append(" records");
            } else if (s.s3Url() != null) {
                sb.append(s.s3Url());
            } else if (s.errorMessage() != null) {
                sb.append(truncate(s.errorMessage(), 200));
            }
            sb.append("\n");
        }

        String link = executionLink(event.getExecutionId());
        if (link != null) sb.append("\nView in console: ").append(link).append("\n");
        return sb.toString();
    }

    // ---------- HTML ----------

    private String htmlBody(NotificationEvent event, List<ServiceSummary> services, boolean failure) {
        String color = failure ? "#c0392b" : "#27ae60";
        String statusWord = failure ? "FAILURE" : "SUCCESS";

        Timestamps ts = computeTimestamps(services);
        StringBuilder rows = new StringBuilder();
        for (ServiceSummary s : services) {
            rows.append("<tr>")
                    .append("<td style=\"padding:6px 10px;border:1px solid #ddd;\">").append(esc(s.serviceId())).append("</td>")
                    .append("<td style=\"padding:6px 10px;border:1px solid #ddd;color:").append(statusColor(s.status())).append(";font-weight:bold;\">").append(esc(s.status())).append("</td>")
                    .append("<td style=\"padding:6px 10px;border:1px solid #ddd;text-align:right;\">").append(renderMetric(s)).append("</td>")
                    .append("<td style=\"padding:6px 10px;border:1px solid #ddd;font-family:monospace;font-size:12px;\">").append(renderDetail(s)).append("</td>")
                    .append("</tr>");
        }

        StringBuilder errorBlock = new StringBuilder();
        if (failure) {
            errorBlock.append("<h3 style=\"color:#c0392b;\">Error</h3>")
                    .append("<pre style=\"background:#f4f4f4;padding:10px;border-left:3px solid #c0392b;white-space:pre-wrap;\">")
                    .append("Error: ").append(esc(errorField(event, "Error"))).append("\n")
                    .append("Cause: ").append(esc(errorField(event, "Cause")))
                    .append("</pre>");
        }

        String link = executionLink(event.getExecutionId());
        StringBuilder linkBlock = new StringBuilder();
        if (link != null) {
            linkBlock.append("<p><a href=\"").append(esc(link))
                    .append("\" style=\"color:#2980b9;\">View execution in AWS console</a></p>");
        }

        return """
            <html><body style="font-family:Arial,sans-serif;font-size:14px;color:#333;">
              <h2 style="color:%s;margin-bottom:4px;">%s</h2>
              <p style="margin-top:0;">Job <strong>%s</strong> %s.</p>
              <table style="border-collapse:collapse;font-size:13px;margin:10px 0;">
                <tr><td style="padding:4px 12px 4px 0;color:#666;">Execution</td><td><code>%s</code></td></tr>
                <tr><td style="padding:4px 12px 4px 0;color:#666;">Started</td><td>%s</td></tr>
                <tr><td style="padding:4px 12px 4px 0;color:#666;">Completed</td><td>%s</td></tr>
                <tr><td style="padding:4px 12px 4px 0;color:#666;">Duration</td><td>%s</td></tr>
              </table>
              %s
              <h3>Per-service summary</h3>
              <table style="border-collapse:collapse;font-size:13px;">
                <thead>
                  <tr style="background:#f4f4f4;">
                    <th style="padding:6px 10px;border:1px solid #ddd;text-align:left;">Service</th>
                    <th style="padding:6px 10px;border:1px solid #ddd;text-align:left;">Status</th>
                    <th style="padding:6px 10px;border:1px solid #ddd;text-align:right;">Records</th>
                    <th style="padding:6px 10px;border:1px solid #ddd;text-align:left;">Details</th>
                  </tr>
                </thead>
                <tbody>%s</tbody>
              </table>
              %s
            </body></html>
            """.formatted(
                color, statusWord,
                esc(event.getJobId()),
                failure ? "failed" : "completed successfully",
                esc(event.getExecutionId()),
                ts.start != null ? esc(ts.start) : "—",
                ts.end != null ? esc(ts.end) : "—",
                (ts.start != null && ts.end != null) ? formatDuration(ts.start, ts.end) : "—",
                errorBlock,
                rows,
                linkBlock);
    }

    private String renderMetric(ServiceSummary s) {
        if (s.recordsProcessed() != null) {
            return String.format("%,d", s.recordsProcessed());
        }
        return "—";
    }

    private String renderDetail(ServiceSummary s) {
        if (s.errorMessage() != null) return esc(truncate(s.errorMessage(), 200));
        if (s.s3Url() != null) return esc(s.s3Url());
        return "";
    }

    private String statusColor(String status) {
        return switch (status == null ? "" : status) {
            case "SUCCESS" -> "#27ae60";
            case "FAILED" -> "#c0392b";
            case "SKIPPED", "NOT_SELECTED" -> "#888";
            default -> "#333";
        };
    }

    // ---------- Helpers ----------

    private String errorField(NotificationEvent event, String key) {
        if (event.getError() == null) return "n/a";
        Object v = event.getError().get(key);
        return v == null ? "n/a" : truncate(v.toString(), 500);
    }

    private record Timestamps(String start, String end) {}

    private Timestamps computeTimestamps(List<ServiceSummary> services) {
        String min = services.stream()
                .map(ServiceSummary::startedAt)
                .filter(java.util.Objects::nonNull)
                .min(String::compareTo).orElse(null);
        String max = services.stream()
                .map(ServiceSummary::completedAt)
                .filter(java.util.Objects::nonNull)
                .max(String::compareTo).orElse(null);
        return new Timestamps(min, max);
    }

    private String formatDuration(String startIso, String endIso) {
        try {
            Duration d = Duration.between(Instant.parse(startIso), Instant.parse(endIso));
            long minutes = d.toMinutes();
            long seconds = d.minusMinutes(minutes).getSeconds();
            return minutes + "m " + seconds + "s";
        } catch (Exception e) {
            return "n/a";
        }
    }

    private String executionLink(String executionId) {
        if (consoleBaseUrl == null || executionId == null) return null;
        return consoleBaseUrl + executionId;
    }

    private String buildConsoleBaseUrl(String region, String stateMachineArn) {
        if (stateMachineArn == null || stateMachineArn.isBlank()) return null;
        // arn:aws:states:us-east-1:123:stateMachine:JobOrchestrator → "JobOrchestrator"
        int idx = stateMachineArn.lastIndexOf(':');
        if (idx < 0) return null;
        String smName = stateMachineArn.substring(idx + 1);
        return "https://" + region + ".console.aws.amazon.com/states/home?region=" + region
                + "#/executions/details/arn%3Aaws%3Astates%3A" + region + "%3A"
                + accountFromArn(stateMachineArn) + "%3Aexecution%3A" + smName + "%3A";
    }

    private String accountFromArn(String arn) {
        // arn:aws:states:region:ACCOUNT:stateMachine:name
        String[] parts = arn.split(":");
        return parts.length >= 5 ? parts[4] : "";
    }

    private static String pad(String s, int width) {
        if (s == null) s = "";
        return s.length() >= width ? s + " " : s + " ".repeat(width - s.length());
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}