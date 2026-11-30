/**
 * Spring Boot entry point for the IAM (Identity and Access Management) Service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class IamServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IamServiceApplication.class, args);
    }
}
