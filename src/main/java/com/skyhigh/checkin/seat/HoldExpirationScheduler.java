package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.session.CheckInService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HoldExpirationScheduler {
    private final CheckInService checkInService;

    public HoldExpirationScheduler(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @Scheduled(fixedDelay = 3000)
    public void expireHolds() {
        checkInService.expireHolds();
    }
}
