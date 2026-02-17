# Workflow Design for SkyHigh Check-in System

This document describes the key workflows and the database schema for the SkyHigh Check-in System.

## 1. Flow Diagrams

### 1.1. Passenger Check-in Flow

```mermaid
graph TD
    A[Passenger Initiates Check-in] --> B{Enter Booking ID & Last Name}
    B --> C{Validate Booking & Passenger Info}
    C -- Invalid --> D[Display Error]
    C -- Valid --> E[Display Flight Details & Available Seats]
    E --> F{Passenger Selects Seat}
    F -- Seat Held --> G{Confirm Seat Selection}
    F -- Seat Not Available --> H{Offer Waitlist or Alternative Seats}
    G --> I{Baggage Declaration (Optional)}
    I -- With Baggage --> J{Baggage Weight & Fee Calculation}
    J --> K{Payment for Excess Baggage (If applicable)}
    K -- Payment Successful --> L[Generate Boarding Pass & Confirmation]
    K -- Payment Failed --> M[Payment Error & Retry Option]
    I -- No Baggage --> L
    H -- Joins Waitlist --> N[Add to Waitlist]
    N --> O[Waitlist Confirmation]
    H -- Selects Alternative --> F
    L --> P[Check-in Complete]
    P --> Q[End]
    M --> K
    D --> B
    O --> Q
```

### 1.2. Seat Hold and Release Workflow

```mermaid
graph TD
    A[Passenger Selects Seat] --> B{System Places Hold on Seat}
    B --> C{Set Hold Expiry Timer (e.g., 120 seconds)}
    C --> D[Display Confirmation with Hold Expiry]
    D -- Passenger Confirms Seat --> E[Confirm Seat Assignment]
    E --> F[Release Hold & Update Seat State to 'OCCUPIED']
    C -- Timer Expires / Passenger Cancels --> G{Release Hold}
    G --> H[Update Seat State to 'AVAILABLE']
    F --> I[End]
    H --> I
```

### 1.3. Waitlist Processing Workflow

```mermaid
graph TD
    A[Seat Becomes Available (e.g., Hold Expires, Cancellation)] --> B{Check Waitlist for Flight/Seat}
    B -- Waitlist Entries Found --> C{Select Top Priority Entry (e.g., oldest)}
    C --> D{Offer Seat to Waitlisted Passenger}
    D -- Passenger Accepts --> E[Assign Seat & Remove from Waitlist]
    E --> F[Generate New Boarding Pass/Confirmation]
    D -- Passenger Declines / No Response --> G{Remove from Waitlist & Offer to Next Priority}
    B -- No Waitlist Entries --> H[Seat Becomes Fully Available]
    F --> I[End]
    G --> B
    H --> I
```

## 2. Database Schema

The database schema is designed to store the state of flights, check-in sessions, seat assignments, and waitlist entries. Key relationships and state history are managed through specific fields.

```mermaid
erDiagram
    flights ||--o{ checkin_sessions : has
    flights ||--o{ seats : has
    checkin_sessions ||--o{ seats : holds_or_confirms
    checkin_sessions ||--o{ waitlist_entries : creates
    flights ||--o{ waitlist_entries : has

    flights {
        BIGSERIAL id PK
        VARCHAR(32) code UNIQUE
        TIMESTAMP WITH TIME ZONE departure_time
        TIMESTAMP WITH TIME ZONE checkin_open
        TIMESTAMP WITH TIME ZONE checkin_close
    }

    checkin_sessions {
        BIGSERIAL id PK
        BIGINT flight_id FK
        VARCHAR(128) booking_id UNIQUE
        VARCHAR(128) passenger_id
        VARCHAR(32) status
        INTEGER baggage_weight_kg
        INTEGER excess_fee_inr
        VARCHAR(128) payment_id
        VARCHAR(256) failure_reason
        TIMESTAMP WITH TIME ZONE created_at
        TIMESTAMP WITH TIME ZONE updated_at
    }

    seats {
        BIGSERIAL id PK
        BIGINT flight_id FK
        VARCHAR(8) seat_number
        VARCHAR(16) state
        BIGINT held_by_session_id FK "REFERENCES checkin_sessions(id)"
        TIMESTAMP WITH TIME ZONE hold_expires_at
        BIGINT confirmed_session_id FK "REFERENCES checkin_sessions(id)"
        BIGINT cancelled_by_session_id FK "REFERENCES checkin_sessions(id)"
        BIGINT version
        TIMESTAMP WITH TIME ZONE created_at
        TIMESTAMP WITH TIME ZONE updated_at
    }

    waitlist_entries {
        BIGSERIAL id PK
        BIGINT flight_id FK
        VARCHAR(8) seat_number
        BIGINT session_id FK
        VARCHAR(16) status
        TIMESTAMP WITH TIME ZONE created_at
        TIMESTAMP WITH TIME ZONE assigned_at
    }
```

**Explanation of Key Tables and State History:**

*   **`flights`**: Stores basic flight information, including check-in open and close times.
*   **`checkin_sessions`**: Represents a passenger's check-in journey. The `status` field tracks the progression (e.g., `STARTED`, `BAGGAGE_PAID`, `COMPLETED`, `FAILED`). `failure_reason` and `payment_id` store history related to potential issues or payment attempts.
*   **`seats`**: Manages the state of each seat. The `state` field (e.g., `AVAILABLE`, `HELD`, `OCCUPIED`, `CANCELLED`) indicates its current status. `held_by_session_id`, `hold_expires_at`, `confirmed_session_id`, and `cancelled_by_session_id` fields maintain a history of which sessions interacted with the seat and when. The `version` field is crucial for optimistic locking, ensuring that concurrent updates to a seat do not lead to data inconsistencies.
*   **`waitlist_entries`**: Tracks passengers waiting for specific seats. The `status` field (e.g., `ACTIVE`, `ASSIGNED`, `REJECTED`) and `assigned_at` timestamp help maintain the history of waitlist interactions.

The use of `created_at` and `updated_at` timestamps in all tables provides a basic audit trail for changes. The `version` field in the `seats` table is a specific mechanism to handle concurrency and implicitly provides a form of state history for seat modifications. Foreign keys establish clear relationships between these entities, ensuring data integrity.