package com.carepulse;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CarePulseApplication {
    public static void main(String[] args) {
        // The pgjdbc driver sends the JVM zone to Postgres; legacy names like Asia/Calcutta are rejected.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(CarePulseApplication.class, args);
    }
}
