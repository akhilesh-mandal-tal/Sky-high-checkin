# SkyHigh Check-in System

## Project Overview

The SkyHigh Check-in System is a backend application designed to manage the self-check-in process for airline passengers. It focuses on providing a correct, concurrent, and efficient system for seat selection, baggage handling, and waitlist management within a single-node environment. The system ensures high-concurrency safety through transactional logic and deterministic mocked external dependencies, prioritizing correctness and a seamless user experience.

## MVP Scope

### Included Features
-   **Seat Lifecycle:** Manages seat states: `AVAILABLE -> HELD -> CONFIRMED`. Cancellation returns a seat to `AVAILABLE`.
-   **Hold TTL:** Seats held for 120 seconds with hybrid expiry mechanisms (write-time guards + scheduled cleanup).
-   **Concurrency Safety:** Ensures safe hold/confirm/cancel operations via conditional SQL updates in PostgreSQL.
-   **Waitlist Management:** Implements FIFO (First-In, First-Out) assignment for waitlisted passengers when seats become available.
-   **Check-in States:** Tracks check-in sessions through states: `IN_PROGRESS`, `WAITING_FOR_PAYMENT`, `COMPLETED`, `FAILED`.
-   **Mock Integrations:** Includes mock baggage and mock payment integrations for development and testing.
-   **Rate Limiting:** Simple in-memory rate limiting applied to the seat map endpoint (`429` response on excess requests).

### Excluded (intentionally for MVP)
-   Real-world payment provider and baggage hardware integration.
-   Distributed locking, cache layers, message brokers, and multi-node deployment logic.
-   Comprehensive authentication/authorization and advanced security controls.
-   Notification infrastructure for assignment or block events.

These exclusions are deemed safe for the MVP phase as correctness is guaranteed by a single database with transactional logic and deterministic mocked external dependencies.

## Architecture and Design Documents

For a detailed understanding of the project, please refer to the following documents:

-   **`PRD.md`**: Product Requirements Document, outlining the problem, goals, key users, and non-functional requirements.
-   **`PROJECT_STRUCTURE.md`**: Explains the project's directory structure and the purpose of each module.
-   **`WORKFLOW_DESIGN.md`**: Details the primary workflows (Passenger Check-in, Seat Hold/Release, Waitlist Processing) with flow diagrams and a description of the database schema.
-   **`ARCHITECTURE.md`**: Describes the high-level architecture, component breakdown, data flow, and scalability considerations.
-   **`API-SPECIFICATION.yml`**: The OpenAPI specification for the REST API endpoints.

## Internal vs External Boundary

### Internal (SkyHigh Core)
-   Seat lifecycle orchestration and state transitions.
-   Session state machine transitions.
-   Waitlist ordering and assignment.
-   Hold expiry and cleanup scheduler.
-   Seat map rate limit enforcement.

### External (Mocked)
-   `PaymentGateway`: A stateless 80/20 success-failure simulation, without database persistence.
-   `BaggageService`: Provides deterministic fee calculation, without database persistence.

Only SkyHigh Core is responsible for mutating seat/session/waitlist data.

## State Machines

### Seat
-   `AVAILABLE -> HELD -> CONFIRMED`
-   `HELD -> AVAILABLE` when expired
-   `CONFIRMED -> AVAILABLE` on cancellation

### Check-In Session
-   Starts in `IN_PROGRESS`
-   Transitions to `WAITING_FOR_PAYMENT` when overweight baggage is added.
-   Returns to `IN_PROGRESS` on successful payment (resumes flow).
-   Transitions to `FAILED` on payment failure.
-   Moves to `COMPLETED` on successful seat confirmation.

## Concurrency and Expiration Strategy

-   **Seat Hold:** Uses conditional updates with state predicates to ensure atomicity.
-   **Confirmation:** Requires the same session ownership and a valid `hold_expires_at` timestamp.
-   **Waitlist Assignment:** Employs FIFO selection with `FOR UPDATE SKIP LOCKED` for concurrent safety.
-   **Expiration:**
    -   Write-time expiration checks ensure correctness.
    -   A scheduler runs every 3 seconds for operational cleanup and waitlist processing.

## API Endpoints

The following REST API endpoints are available:

-   `GET /flights/{flightId}/seats`
-   `POST /flights/{flightId}/seats/{seatNumber}/hold`
-   `POST /checkin/{sessionId}/confirm`
-   `POST /checkin/{sessionId}/cancel`
-   `POST /checkin/{sessionId}/baggage`
-   `POST /checkin/{sessionId}/payment`
-   `POST /flights/{flightId}/waitlist`

The complete OpenAPI specification can be found in `API-SPECIFICATION.yml`.

## Getting Started

### Prerequisites

-   Docker and Docker Compose installed on your system.
-   Maven (if you plan to build the project manually outside of Docker).

### Database Setup

The project uses PostgreSQL. The `docker-compose.yml` file handles the database setup automatically. On application startup, `schema.sql` is used to drop and recreate the database schema, and `data.sql` populates it with initial seed data.

### Running the Application (with Docker Compose)

To set up the database and run the Spring Boot application along with any background workers, execute the following command in the project root directory:

```bash
docker compose up --build
```

This command will:
1.  Build the Docker image for the Spring Boot application (if not already built or if changes are detected).
2.  Start a PostgreSQL database container.
3.  Start the Spring Boot application container.

The application will be accessible at `http://localhost:8080` and the PostgreSQL database will be running on `localhost:5432`.

### Seed Data

The `data.sql` script provides initial data for testing:
-   **Flight:** `id=1`, `code=SH101`
-   **Seats:** `1A`, `1B`, `1C`, `2A`, `2B`, `2C` (all initially `AVAILABLE`)

## Quick Verification Scenarios

You can test the core functionalities with the following scenarios:

1.  **Seat Race:** Send simultaneous hold requests for the same seat. Expect one request to succeed and others to return a `409` conflict status.
2.  **Hold Expiry:** Hold a seat, wait for more than 120 seconds, and then attempt to confirm it. Expect a `410 HOLD_EXPIRED` status.
3.  **Waitlist Assignment:** Join the waitlist for a seat that is currently busy. Then, cancel the confirmed holder of that seat. The next FIFO entry on the waitlist should become `ASSIGNED` and receive a hold.
4.  **Payment Pause/Resume:**
    -   Add overweight baggage (`>25kg`) to a check-in session. The session should transition to `WAITING_FOR_PAYMENT`.
    -   Call the payment endpoint:
        -   Upon success, the session should return to `IN_PROGRESS`.
        -   Upon failure, the session should transition to `FAILED`.
5.  **Rate Limit:** Issue rapid requests to the seat map endpoint from the same source. Expect temporary `429` (Too Many Requests) responses.
