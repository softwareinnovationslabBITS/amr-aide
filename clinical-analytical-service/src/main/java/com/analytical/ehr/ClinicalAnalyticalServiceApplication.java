/**
 * Spring Boot entry point for the EHR Analytical Service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.ehr;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@SpringBootApplication
@EnableCaching
public class ClinicalAnalyticalServiceApplication {

    private static final Logger logger = LoggerFactory.getLogger(ClinicalAnalyticalServiceApplication.class);

    /** Launches the Clinical AMR Analytical Service application. */
    public static void main(String[] args) {
        logger.info("Starting Clinical AMR Analytical Service");
        SpringApplication.run(ClinicalAnalyticalServiceApplication.class, args);
    }
}
