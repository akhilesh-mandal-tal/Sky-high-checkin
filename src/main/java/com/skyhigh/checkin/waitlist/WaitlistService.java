package com.skyhigh.checkin.waitlist;

import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.seat.SeatRepository;
import com.skyhigh.checkin.waitlist.api.JoinWaitlistResponse;
import com.skyhigh.checkin.waitlist.model.WaitlistEntry;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WaitlistService {
    private WaitlistRepository waitlistRepository;
    private SeatRepository seatRepository;
    private Clock clock = Clock.systemUTC();
    private long holdTtlSeconds = 120;

    @Autowired
    public void setWaitlistRepository(WaitlistRepository waitlistRepository) {
        this.waitlistRepository = waitlistRepository;
    }

    @Autowired
    public void setSeatRepository(SeatRepository seatRepository) {
        this.seatRepository = seatRepository;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Value("${skyhigh.hold.ttl-seconds:120}")
    public void setHoldTtlSeconds(long holdTtlSeconds) {
        this.holdTtlSeconds = holdTtlSeconds;
    }

    @Transactional
    public JoinWaitlistResponse joinWaitlist(long flightId, String seatNumber, long sessionId) {
        long waitlistEntryId = waitlistRepository.addActive(flightId, seatNumber, sessionId);
        if (waitlistEntryId < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "WAITLIST_DUPLICATE", "Session already has an active waitlist entry.");
        }

        assignFromWaitlist(flightId, seatNumber);

        WaitlistEntry entry = waitlistRepository.findById(waitlistEntryId)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "WAITLIST_NOT_FOUND",
                        "Waitlist entry missing after creation."));

        return JoinWaitlistResponse.builder()
                .waitlistEntryId(waitlistEntryId)
                .sessionId(sessionId)
                .flightId(flightId)
                .seatNumber(seatNumber)
                .waitlistStatus(entry.status().name())
                .message(entry.status().name().equals("ASSIGNED")
                        ? "Seat hold assigned from waitlist."
                        : "Joined waitlist successfully.")
                .build();
    }

    @Transactional
    public void assignFromWaitlist(long flightId, String seatNumber) {
        waitlistRepository.nextActiveForSeatForUpdate(flightId, seatNumber).ifPresent(entry -> {
            OffsetDateTime now = OffsetDateTime.now(clock);
            OffsetDateTime holdExpiry = now.plusSeconds(holdTtlSeconds);
            int assigned = seatRepository.assignHoldFromWaitlist(
                    flightId,
                    seatNumber,
                    entry.sessionId(),
                    holdExpiry
            );
            if (assigned == 1) {
                waitlistRepository.markAssigned(entry.id());
            }
        });
    }

    public void cancelActiveBySession(long sessionId) {
        waitlistRepository.cancelActiveBySession(sessionId);
    }
}
