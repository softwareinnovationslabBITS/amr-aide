# Developer and Agent Guidelines

This document outlines key architectural principles, development practices, and repository standards for human contributors and automated coding agents working on the AMR AIDE codebase.

---

## 1. System Overview and Service Boundaries

AMR AIDE is a dual-domain clinical and surveillance antimicrobial resistance analytics platform. Maintain clear boundaries between microservices and do not introduce cross-service circular dependencies:

* **Ingestion Service** (`ingestion-service/`): Handles multi-file dataset profiling, AI-driven schema mapping, Groovy transformation script execution inside a secure sandbox, and relational database staging.
* **Clinical Analytical Service** (`clinical-analytical-service/`): Manages EHR microbiology data, patient encounter history, culture orders, and Antibiogram matrix calculations.
* **Surveillance Analytical Service** (`surveillance-analytical-service/`): Serves longitudinal isolate surveillance data, AWaRe drug classifications, and geographic resistance patterns.
* **Talk-To-Data Service** (`talk-to-data-service/`): Translates natural language questions into read-only SQL, incorporating schema metadata and SQL AST safety validation.
* **Web Gateway** (`web-gateway/`): React TypeScript frontend providing interactive dashboards, antibiogram matrices, raw data browsing, and the Ingestion Studio.
* **Inference Service** (`inference-service/`): Python service hosting ML phenotype resistance prediction models.
* **Platform Gateway & IAM** (`spring-cloud-gateway/`, `iam-service/`): Reverse proxy routing, JWT token validation, and role-based access control.

---

## 2. Architecture Maintenance Rules

* **Decoupled Architecture**: Keep services independently deployable. Shared logic across services must be implemented through API contracts or standard utilities, never through direct shared code coupling.
* **Configuration Management**: Strictly externalize all secrets, URLs, and runtime credentials into environment variables (`.env`). Never hardcode host addresses, tokens, or passwords in source code.
* **Database Invariants**: Keep canonical analytical views read-only. Analytical queries must project explicit column lists rather than `SELECT *`.
* **Container Standards**: Maintain multi-stage Docker builds. Enforce non-root execution (`USER appuser`) in all runtime images. Preserve health check endpoints (`/health` or `/actuator/health`).

---

## 3. Code Style and Quality Standards

* **Idiomatic Patterns**:
  * **Java**: Use modern Java 17 features, Spring Boot standard conventions, clean DTOs, constructor injection with Lombok, and clear layer separation (Controller -> Service -> Repository).
  * **TypeScript / React**: Use functional components, custom hooks, explicit typing, and modular CSS classes.
  * **Python**: Follow PEP 8 guidelines with clean type hints where appropriate.
* **Modularity and File Size**: Avoid monolithic files. Break complex logic into cohesive helper services or components rather than building bloated classes.
* **Representative Naming**: Use clear, self-explanatory names for classes, methods, functions, and database columns. Avoid vague or single-letter identifiers outside short loops.
* **Comment Integrity**:
  * Write concise, technical comments explaining non-obvious domain logic ("why"), rather than restating what the code does ("what").
  * Do not add generic AI boilerplate, excessive formatting, or repetitive disclaimers.
  * Preserve existing comments and docstrings when modifying adjacent code.

---

## 4. Testing Philosophy

* **Test Software Logic**: Service-local unit tests must test parsers, normalizers, AST security validators, and algorithmic logic.
* **No Fragile Query Assertions**: Benchmark evaluation queries are empirical datasets that evolve over time. They belong in external CSV or data files, not hardcoded into unit test count assertions. Never write unit tests that fail simply because the number of evaluation questions increased.
* **Integration Separation**: Live verification scripts remain local and require a running deployment. Keep service unit tests runnable without live service dependencies.

---

## 5. Data Privacy and Repository Hygiene

* **Data Isolation**: Never commit local data directories (`data/`), raw CSV records, or synthetic patient identifiers to Git. The `.gitignore` configuration must exclude `data/`.
* **Scientific Typography**:
  * Organisms (*Genus* and *species*) must be styled in biological italics in UI tables and visualizations.
  * Antibiotics, drug classes, and families remain standard Roman text.
