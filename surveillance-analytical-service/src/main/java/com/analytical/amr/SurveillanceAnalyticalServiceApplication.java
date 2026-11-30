/**
 * Spring Boot entry point for the AMR Analytical Service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.amr;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@SpringBootApplication
@EnableCaching
public class SurveillanceAnalyticalServiceApplication {

    private static final Logger logger = LoggerFactory.getLogger(SurveillanceAnalyticalServiceApplication.class);

    /** Launches the Surveillance AMR Analytical Service Spring Boot application. */
    public static void main(String[] args) {
        logger.info("Starting Surveillance AMR Analytical Service");
        SpringApplication.run(SurveillanceAnalyticalServiceApplication.class, args);
    }
}
