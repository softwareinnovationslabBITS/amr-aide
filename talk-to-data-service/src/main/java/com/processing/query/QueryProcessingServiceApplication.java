/**
 * Spring Boot entry point for the Query Processing Service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.processing.query;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class QueryProcessingServiceApplication {

    /** Launches the Query Processing Service application. */
    public static void main(String[] args) {
        SpringApplication.run(QueryProcessingServiceApplication.class, args);
    }
}
