# SkyHigh Core - Digital Check-In MVP

SkyHigh Core is a correctness-first MVP backend for handling airline self check-in seat lifecycle with high-concurrency safety in a single-node environment.

## MVP Scope

### Included
- Seat lifecycle: `AVAILABLE -> HELD -> CONFIRMED`, cancellation returns seat to `AVAILABLE`.
- Hold TTL: 120 seconds with hybrid expiry (write-time guards + scheduled cleanup).
- Concurrency-safe hold/confirm/cancel via conditional SQL updates in PostgreSQL.
- Waitlist FIFO assignment on seat release.
- Check-in states: `IN_PROGRESS`, `WAITING_FOR_PAYMENT`, `COMPLETED`, `FAILED`.
- Mock baggage and mock payment integration.
- Simple in-memory rate limiting for seat map endpoint (`429` on excess requests).

### Excluded (intentionally)
- Real payment provider and real baggage hardware integration.
- Distributed locking, cache layers, message brokers, and multi-node deployment logic.
- Authentication/authorization and advanced security controls.
- Notification infrastructure (assignment or block events are not part of MVP).

These exclusions are safe for MVP because correctness is guaranteed by a single database with transactional logic and deterministic mocked external dependencies.

## Internal vs External Boundary

### Internal (SkyHigh Core)
- Seat lifecycle orchestration and state transitions.
- Session state machine transitions.
- Waitlist ordering and assignment.
- Hold expiry and cleanup scheduler.
- Seat map rate limit enforcement.

### External (Mocked)
- `PaymentGateway` (stateless 80/20 success-failure simulation, no DB).
- `BaggageService` (deterministic fee calculation, no DB).

Only SkyHigh Core mutates seat/session/waitlist data.

## State Machines

### Seat
- `AVAILABLE -> HELD -> CONFIRMED`
- `HELD -> AVAILABLE` when expired
- `CONFIRMED -> AVAILABLE` on cancellation

### Check-In Session
- Start in `IN_PROGRESS`
- `IN_PROGRESS -> WAITING_FOR_PAYMENT` when overweight baggage is added
- `WAITING_FOR_PAYMENT -> IN_PROGRESS` on payment success (resume flow)
- `WAITING_FOR_PAYMENT -> FAILED` on payment failure
- `IN_PROGRESS -> COMPLETED` on successful seat confirmation

## Concurrency and Expiration Strategy

- Seat hold uses one conditional update with state predicates.
- Confirmation requires same session ownership and `hold_expires_at > now()`.
- Waitlist assignment uses FIFO selection with `FOR UPDATE SKIP LOCKED`.
- Expiration uses:
  - write-time expiration checks for correctness
  - scheduler every 3 seconds for operational cleanup and waitlist wake-up

## API List

- `GET /flights/{flightId}/seats`
- `POST /flights/{flightId}/seats/{seatNumber}/hold`
- `POST /checkin/{sessionId}/confirm`
- `POST /checkin/{sessionId}/cancel`
- `POST /checkin/{sessionId}/baggage`
- `POST /checkin/{sessionId}/payment`
- `POST /flights/{flightId}/waitlist`

OpenAPI spec is at `openapi.yaml`.

## Local Run (Single Command)

```bash
docker compose up --build
```

The app starts on `http://localhost:8080` and PostgreSQL on `localhost:5432`.
Schema is dropped and recreated on startup via `schema.sql`, then seeded with `data.sql`.

## Seed Data

- Flight: `id=1`, `code=SH101`
- Seats: `1A`, `1B`, `1C`, `2A`, `2B`, `2C` all initially `AVAILABLE`

## Quick Verification Scenarios

1. **Seat race**: send simultaneous hold requests for same seat; expect one success, others `409`.
2. **Hold expiry**: hold a seat, wait >120s, then confirm; expect `410 HOLD_EXPIRED`.
3. **Waitlist assignment**: join waitlist for a busy seat, then cancel confirmed holder; next FIFO entry becomes `ASSIGNED` and receives a hold.
4. **Payment pause/resume**:
   - add overweight baggage (`>25kg`) => `WAITING_FOR_PAYMENT`
   - call payment endpoint:
     - success => session returns to `IN_PROGRESS`
     - failure => session becomes `FAILED`
5. **Rate limit**: issue rapid requests to seat map endpoint from same source; expect temporary `429`.
