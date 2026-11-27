package com.example.jobplatform.common.model;

public enum JobStatusEnum {
    PENDING, RUNNING, SUCCESS, FAILED, SKIPPED, PARTIAL;

    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED || this == SKIPPED;
    }
}