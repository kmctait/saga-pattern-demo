package com.example.sagademo.core;

/**
 * Failure injection for the demo. Each scenario describes a different point
 * in the saga: before any work, mid-way through the compensable steps, at the
 * pivot, or after the pivot where compensation is no longer allowed.
 */
public enum Scenario {
    HAPPY_PATH(
            "Happy path",
            "Every participant succeeds.",
            "COMPLETED with no compensations"),
    FLIGHT_UNAVAILABLE(
            "Flight unavailable",
            "The first compensable step fails, so there is nothing to undo.",
            "FAILED with no compensations"),
    HOTEL_SOLD_OUT(
            "Hotel sold out",
            "The hotel fails after the flight is reserved.",
            "COMPENSATED: flight released"),
    CAR_UNAVAILABLE(
            "Car unavailable",
            "The car fails after flight and hotel are reserved.",
            "COMPENSATED: hotel and flight released"),
    PAYMENT_DECLINED(
            "Payment declined",
            "The pivot transaction fails after all three reservations.",
            "COMPENSATED: car, hotel, and flight released"),
    FLAKY_TICKETING(
            "Flaky ticketing",
            "Ticket issuance fails twice, then succeeds on the third attempt.",
            "COMPLETED after two retries"),
    CAPTURE_FLAKY(
            "Flaky payment capture",
            "Payment capture times out once; the idempotent retry succeeds.",
            "COMPLETED after one retry"),
    COMPENSATION_FAILURE(
            "Compensation failure",
            "Payment is declined and the hotel cancellation then fails.",
            "COMPENSATION_FAILED: manual intervention required"),
    TICKETING_OUTAGE(
            "Ticketing outage",
            "Payment is authorized, but ticketing never succeeds.",
            "NEEDS_ATTENTION: the pivot has passed");

    private final String label;
    private final String description;
    private final String expectedOutcome;

    Scenario(String label, String description, String expectedOutcome) {
        this.label = label;
        this.description = description;
        this.expectedOutcome = expectedOutcome;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public String expectedOutcome() {
        return expectedOutcome;
    }

    public boolean flightAvailable() {
        return this != FLIGHT_UNAVAILABLE;
    }

    public boolean hotelAvailable() {
        return this != HOTEL_SOLD_OUT;
    }

    public boolean carAvailable() {
        return this != CAR_UNAVAILABLE;
    }

    public boolean paymentApproved() {
        return this != PAYMENT_DECLINED && this != COMPENSATION_FAILURE;
    }

    public boolean hotelCompensationFails() {
        return this == COMPENSATION_FAILURE;
    }

    public int captureFailuresBeforeSuccess() {
        return this == CAPTURE_FLAKY ? 1 : 0;
    }

    public int ticketFailuresBeforeSuccess() {
        return switch (this) {
            case FLAKY_TICKETING -> 2;
            case TICKETING_OUTAGE -> Integer.MAX_VALUE;
            default -> 0;
        };
    }
}
