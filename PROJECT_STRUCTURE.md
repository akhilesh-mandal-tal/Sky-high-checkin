# Project Structure for SkyHigh Check-in System

This document outlines the directory and module structure of the SkyHigh Check-in System, explaining the purpose of each component.

```
.
├── business_requirement.txt
├── chats/
├── docker-compose.yml
├── Dockerfile
├── docs/
├── Makefile
├── mvnw*
├── mvnw.cmd
├── openapi.yaml
├── pom.xml
├── PRD.md
├── README.md
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/
│   │   │       └── skyhigh/
│   │   │           └── checkin/
│   │   │               ├── api/             # REST API controllers and DTOs
│   │   │               ├── CheckinApplication.java # Main Spring Boot application entry point
│   │   │               ├── flight/          # Flight-related entities, repositories, and services
│   │   │               ├── integration/     # Integration with external services (e.g., payment gateways)
│   │   │               ├── seat/            # Seat management, selection, and hold logic
│   │   │               ├── session/         # Check-in session management and baggage handling
│   │   │               └── waitlist/        # Waitlist management for seats
│   │   └── resources/     # Application resources (e.g., application.yaml, SQL scripts)
│   │       ├── application.yaml   # Spring Boot application configuration
│   │       ├── data.sql           # Initial data for the database
│   │       └── schema.sql         # Database schema definition
│   └── test/
│       └── java/
│           └── com/
│               └── skyhigh/
│                   └── checkin/   # Unit and integration tests
└── target/              # Build output directory
```

## Folder and Module Descriptions

*   **`/` (Root Directory):** Contains project-level configuration files, build scripts, and documentation.
    *   `business_requirement.txt`: Original business requirements for the project.
    *   `docker-compose.yml`: Docker Compose configuration for setting up the application and its dependencies (e.g., PostgreSQL).
    *   `Dockerfile`: Dockerfile for building the application's Docker image.
    *   `Makefile`: Contains various commands for building, running, and managing the project.
    *   `openapi.yaml`: OpenAPI specification for the REST API (will be renamed to `API-SPECIFICATION.yml`).
    *   `pom.xml`: Maven Project Object Model file, defining project dependencies and build lifecycle.
    *   `PRD.md`: Product Requirements Document.
    *   `README.md`: Project overview, setup instructions, and how to run the application.

*   **`src/`:** Source code directory.
    *   **`main/`:** Main application source code.
        *   **`java/`:** Java source code.
            *   **`com.skyhigh.checkin/` (Base Package):** Contains the core application logic, divided into several modules:
                *   **`api/`:** Houses the REST API controllers and Data Transfer Objects (DTOs) that define the external interface of the application.
                *   **`CheckinApplication.java`:** The main class that bootstraps the Spring Boot application.
                *   **`flight/`:** Manages flight-related data, including flight schedules and details. Contains entities, repositories, and services specific to flights.
                *   **`integration/`:** Handles integration with external systems, such as payment gateways or other airline services.
                *   **`seat/`:** Contains the logic for seat management, including seat selection, holding, and assignment. Deals with concurrency and availability.
                *   **`session/`:** Manages the entire check-in session for a passenger, including baggage handling, payment processing, and overall check-in status.
                *   **`waitlist/`:** Implements the functionality for managing waitlists for seats, allowing passengers to queue for desired seats when unavailable.
        *   **`resources/`:** Contains non-Java resources.
            *   `application.yaml`: Spring Boot application configuration, including database settings, rate limiting, and custom properties.
            *   `data.sql`: SQL script to populate the database with initial sample data.
            *   `schema.sql`: SQL script defining the database tables and their relationships.
    *   **`test/`:** Contains unit and integration tests for the application.

*   **`target/`:** Directory where compiled classes and build artifacts (e.g., JAR files) are stored by Maven.
