package com.example.jobplatform.service2;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.service2.service.Service2Orchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContext;

public class Service2LambdaHandler implements RequestHandler<JobRequest, JobResponse> {

    private static final Logger log = LoggerFactory.getLogger(Service2LambdaHandler.class);

    private static final ApplicationContext CTX = new SpringApplicationBuilder(Service2Application.class)
            .web(WebApplicationType.NONE)
            .run();
    private static final Service2Orchestrator ORCHESTRATOR = CTX.getBean(Service2Orchestrator.class);

    @Override
    public JobResponse handleRequest(JobRequest request, Context context) {
        log.info("Service 2 invoked: executionId={} jobId={}",
                request != null ? request.getExecutionId() : null,
                request != null ? request.getJobId() : null);
        return ORCHESTRATOR.process(request);
    }
}