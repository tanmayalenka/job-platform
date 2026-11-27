package com.example.jobplatform.trigger.controller;

import com.example.jobplatform.trigger.dto.TriggerJobRequest;
import com.example.jobplatform.trigger.dto.TriggerJobResponse;
import com.example.jobplatform.trigger.service.JobTriggerService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobTriggerController {

    private final JobTriggerService triggerService;

    public JobTriggerController(JobTriggerService triggerService) {
        this.triggerService = triggerService;
    }

    @PostMapping("/{jobId}/trigger")
    public ResponseEntity<TriggerJobResponse> trigger(
            @PathVariable String jobId,
            @RequestBody(required = false) TriggerJobRequest request) {
        if (request == null) request = new TriggerJobRequest();
        return ResponseEntity.accepted()
                .body(triggerService.trigger(jobId, request));
    }
}