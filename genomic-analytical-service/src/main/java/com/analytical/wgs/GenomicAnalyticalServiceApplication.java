/**
 * Spring Boot entry point for the WGS Analytical Service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.wgs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@SpringBootApplication
@EnableCaching
public class GenomicAnalyticalServiceApplication {

    private static final Logger logger = LoggerFactory.getLogger(GenomicAnalyticalServiceApplication.class);

    /** Launches the Genomic AMR Analytical Service application. */
    public static void main(String[] args) {
        logger.info("Starting Genomic AMR Analytical Service");
        SpringApplication.run(GenomicAnalyticalServiceApplication.class, args);
    }
}
