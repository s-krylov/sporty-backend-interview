package com.sporty.ticketing.api.response;

public record ApiError(
        int code,
        String message
) {
}
