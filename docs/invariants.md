# SkyHigh Core Invariants

## Seat lifecycle invariants
- A seat can transition from `AVAILABLE` to `HELD` only once per successful hold request.
- A seat in `HELD` can transition to `CONFIRMED` only if `hold_expires_at > now()` and the same `session_id` confirms.
- A seat in `HELD` transitions to `AVAILABLE` when hold expires.
- A seat in `CONFIRMED` transitions to `AVAILABLE` on cancellation.

## Session invariants
- `IN_PROGRESS` is the default state after hold.
- `WAITING_FOR_PAYMENT` is set only when baggage validation finds overweight baggage.
- Payment success returns session to `IN_PROGRESS` so check-in can continue.
- `COMPLETED` is set only after successful seat confirmation.
- `FAILED` is set only after payment failure.

## Waitlist invariants
- Waitlist ordering is FIFO by `created_at`.
- At most one `ACTIVE` waitlist entry per `(flight_id, session_id)`.
- Assignment from waitlist and seat transition to `HELD` happen in one DB transaction.
