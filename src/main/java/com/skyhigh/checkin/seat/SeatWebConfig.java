package com.skyhigh.checkin.seat;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SeatWebConfig implements WebMvcConfigurer {
    private final SeatMapRateLimiterInterceptor seatMapRateLimiterInterceptor;

    public SeatWebConfig(SeatMapRateLimiterInterceptor seatMapRateLimiterInterceptor) {
        this.seatMapRateLimiterInterceptor = seatMapRateLimiterInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(seatMapRateLimiterInterceptor)
                .addPathPatterns("/flights/*/seats");
    }
}
