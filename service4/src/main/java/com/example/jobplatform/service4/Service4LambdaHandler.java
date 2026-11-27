package com.example.jobplatform.service4;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.service4.service.Service4Orchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContext;

public class Service4LambdaHandler implements RequestHandler<JobRequest, JobResponse> {

    private static final Logger log = LoggerFactory.getLogger(Service4LambdaHandler.class);

    private static final ApplicationContext CTX = new SpringApplicationBuilder(Service4Application.class)
            .web(WebApplicationType.NONE)
            .run();
    private static final Service4Orchestrator ORCHESTRATOR = CTX.getBean(Service4Orchestrator.class);

    @Override
    public JobResponse handleRequest(JobRequest request, Context context) {
        log.info("Service 4 invoked: executionId={} jobId={}",
                request != null ? request.getExecutionId() : null,
                request != null ? request.getJobId() : null);
        return ORCHESTRATOR.process(request);
    }
}