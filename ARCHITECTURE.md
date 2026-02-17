# Architecture for SkyHigh Check-in System

This document describes the overall architecture of the SkyHigh Check-in System, including its components and their interactions.

## 1. High-Level Architecture Diagram

```mermaid
graph LR
    A[Passenger Web/Mobile App] -->|HTTP/S| B(Load Balancer)
    B --> C[Spring Boot Check-in Service]
    C -->|JDBC| D[PostgreSQL Database]
    C -->|REST/Queue| E[External Payment Gateway]
    C -->|Async Messaging| F[Background Workers / Microservices]
    G[Airline Staff Portal] -->|HTTP/S| B
    B --> C
```

## 2. Component Breakdown

### 2.1. Client Applications

*   **Passenger Web/Mobile App:** The primary interface for passengers to perform self-check-in, select seats, declare baggage, and make payments. Communicates with the Spring Boot Check-in Service via RESTful APIs.
*   **Airline Staff Portal:** Used by ground crew and airline agents to manage check-in exceptions, assist passengers, and monitor flight status. Also interacts with the Spring Boot Check-in Service via RESTful APIs.

### 2.2. Core Services

*   **Load Balancer:** Distributes incoming traffic across multiple instances of the Spring Boot Check-in Service to ensure high availability and scalability. (e.g., Nginx, AWS ELB, GCP Load Balancer)
*   **Spring Boot Check-in Service:**
    *   The core backend application developed using Spring Boot.
    *   Provides RESTful APIs for all check-in related functionalities (flight details, seat selection, baggage, payment initiation, waitlist management).
    *   Handles business logic, data validation, and interacts with the PostgreSQL Database and External Payment Gateway.
    *   Includes modules for `flight`, `seat`, `session`, `waitlist`, and `api` as described in `PROJECT_STRUCTURE.md`.
    *   Implements rate limiting to protect against abuse and ensure fair resource usage.
    *   Manages seat holds with a Time-To-Live (TTL) mechanism.
*   **PostgreSQL Database:**
    *   The primary data store for all application data, including flights, check-in sessions, seats, and waitlist entries.
    *   Chosen for its reliability, transactional integrity, and advanced features like strong consistency and support for complex queries.
    *   Schema designed for efficient storage and retrieval of check-in related information, including versioning for optimistic locking on seats.

### 2.3. External Integrations

*   **External Payment Gateway:** Handles secure processing of payments for excess baggage fees. The Spring Boot service integrates with this gateway (e.g., Stripe, PayPal, a custom airline payment system) via REST APIs or SDKs.

### 2.4. Asynchronous Processing

*   **Background Workers / Microservices:**
    *   These are separate processes or microservices that handle tasks asynchronously to avoid blocking the main check-in flow.
    *   **Potential tasks include:**
        *   **Seat Hold Expiry Monitor:** Regularly checks for expired seat holds and releases seats back to availability.
        *   **Waitlist Processor:** Periodically checks for newly available seats and assigns them to waitlisted passengers based on priority.
        *   **Notification Service:** Sends email or SMS confirmations to passengers after successful check-in or waitlist assignment.
        *   **Analytics/Reporting:** Processes check-in data for business intelligence and operational reporting.
    *   Communication with the main Spring Boot service can be via message queues (e.g., RabbitMQ, Kafka) or event buses, ensuring loose coupling and resilience.

## 3. Data Flow

1.  **Passenger initiates check-in:** Client application sends booking details to the Spring Boot Check-in Service.
2.  **Service validates and retrieves data:** Check-in Service fetches flight and passenger details from the PostgreSQL Database.
3.  **Seat Selection:** Passenger selects a seat. The Check-in Service attempts to place a hold on the seat in the database (using optimistic locking).
4.  **Baggage Declaration & Payment:** If excess baggage is declared, the Check-in Service calculates fees and initiates a payment transaction with the External Payment Gateway.
5.  **Confirmation:** Upon successful seat confirmation and/or payment, the Check-in Service updates the database and generates a boarding pass/confirmation. This might also trigger an asynchronous notification via a Background Worker.
6.  **Waitlist Management:** If a desired seat is unavailable, the passenger can join a waitlist. The Check-in Service records this in the database, and a Background Worker will process waitlist entries when seats become available.

## 4. Scalability and Reliability Considerations

*   **Horizontal Scaling:** The Spring Boot Check-in Service can be scaled horizontally by adding more instances behind the load balancer.
*   **Database Replication:** PostgreSQL can be configured with master-replica replication for read scalability and high availability.
*   **Asynchronous Processing:** Offloading long-running or non-critical tasks to background workers improves the responsiveness and resilience of the main service.
*   **Rate Limiting:** Protects the API from traffic spikes and malicious attacks.
*   **Optimistic Locking:** Ensures data consistency and prevents race conditions for concurrent updates, especially for seat selection.
*   **Fault Tolerance:** Components are designed to be loosely coupled, allowing individual services to fail without bringing down the entire system.
