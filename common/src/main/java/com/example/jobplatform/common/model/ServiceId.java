package com.example.jobplatform.common.model;

/*Strong typing prevents typos in DynamoDB sort keys and Step Functions routing.*/
public enum ServiceId {
    SERVICE_1("SERVICE_1"),
    SERVICE_2("SERVICE_2"),
    SERVICE_3("SERVICE_3"),
    SERVICE_4("SERVICE_4");

    private final String value;
    ServiceId(String value) { this.value = value; }
    public String value() { return value; }

    public static ServiceId from(String s) {
        for (ServiceId id : values()) {
            if (id.value.equals(s)) return id;
        }
        throw new IllegalArgumentException("Unknown ServiceId: " + s);
    }
}