package com.skyhigh.checkin.session;

import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.integration.baggage.BaggageService;
import com.skyhigh.checkin.integration.baggage.BaggageValidationResult;
import com.skyhigh.checkin.integration.payment.PaymentGateway;
import com.skyhigh.checkin.integration.payment.PaymentRequest;
import com.skyhigh.checkin.integration.payment.PaymentResult;
import com.skyhigh.checkin.integration.payment.PaymentStatus;
import com.skyhigh.checkin.session.api.AddBaggageResponse;
import com.skyhigh.checkin.session.api.PayBaggageFeeResponse;
import com.skyhigh.checkin.session.model.CheckInSession;
import com.skyhigh.checkin.session.model.SessionStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BaggagePaymentService {
    private CheckInSessionRepository checkInSessionRepository;
    private BaggageService baggageService;
    private PaymentGateway paymentGateway;

    @Autowired
    public void setCheckInSessionRepository(CheckInSessionRepository checkInSessionRepository) {
        this.checkInSessionRepository = checkInSessionRepository;
    }

    @Autowired
    public void setBaggageService(BaggageService baggageService) {
        this.baggageService = baggageService;
    }

    @Autowired
    public void setPaymentGateway(PaymentGateway paymentGateway) {
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public AddBaggageResponse addBaggage(CheckInSession session, int weightKg) {
        if (session.status() == SessionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_COMPLETED", "Cannot add baggage after completion.");
        }

        BaggageValidationResult validationResult = baggageService.validate(weightKg);
        SessionStatus newStatus = validationResult.paymentRequired()
                ? SessionStatus.WAITING_FOR_PAYMENT
                : SessionStatus.IN_PROGRESS;

        checkInSessionRepository.markBaggageResult(
                session.id(),
                validationResult.weightKg(),
                validationResult.feeInr(),
                newStatus
        );

        return AddBaggageResponse.builder()
                .sessionId(session.id())
                .weightKg(validationResult.weightKg())
                .excessKg(validationResult.excessKg())
                .feeInr(validationResult.feeInr())
                .sessionState(newStatus.name())
                .build();
    }

    @Transactional
    public PayBaggageFeeResponse payBaggageFee(CheckInSession session) {
        if (session.status() != SessionStatus.WAITING_FOR_PAYMENT) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_WAITING_FOR_PAYMENT",
                    "Session is not waiting for payment.");
        }

        int amountInr = session.excessFeeInr() == null ? 0 : session.excessFeeInr();
        PaymentResult paymentResult = paymentGateway.processPayment(
                new PaymentRequest(session.id(), session.passengerId(), amountInr)
        );

        if (paymentResult.status() == PaymentStatus.SUCCESS) {
            checkInSessionRepository.markPaymentSuccess(session.id(), paymentResult.paymentId());
            return PayBaggageFeeResponse.builder()
                    .sessionId(session.id())
                    .paymentStatus(paymentResult.status().name())
                    .paymentId(paymentResult.paymentId())
                    .sessionState(SessionStatus.IN_PROGRESS.name())
                    .message(paymentResult.message())
                    .build();
        }

        checkInSessionRepository.markPaymentFailure(session.id(), paymentResult.message());
        return PayBaggageFeeResponse.builder()
                .sessionId(session.id())
                .paymentStatus(paymentResult.status().name())
                .paymentId(null)
                .sessionState(SessionStatus.FAILED.name())
                .message(paymentResult.message())
                .build();
    }
}
