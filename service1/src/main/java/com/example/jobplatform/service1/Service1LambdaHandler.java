package com.example.jobplatform.service1;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.service1.service.Service1Orchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContext;

public class Service1LambdaHandler implements RequestHandler<JobRequest, JobResponse> {

    private static final Logger log = LoggerFactory.getLogger(Service1LambdaHandler.class);

    /** Built once per cold start; JVM static init is thread-safe. */
    private static final ApplicationContext CTX = new SpringApplicationBuilder(Service1Application.class)
            .web(WebApplicationType.NONE)
            .run();
    private static final Service1Orchestrator ORCHESTRATOR = CTX.getBean(Service1Orchestrator.class);

    @Override
    public JobResponse handleRequest(JobRequest request, Context context) {
        log.info("Service 1 invoked: executionId={} jobId={}",
                request != null ? request.getExecutionId() : null,
                request != null ? request.getJobId() : null);
        return ORCHESTRATOR.process(request);
    }
}