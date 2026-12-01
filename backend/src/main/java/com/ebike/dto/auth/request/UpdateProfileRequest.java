package com.ebike.dto.auth.request;

public record UpdateProfileRequest(
    String firstName,
    String lastName,
    String email,
    /** Required only when the email changes. */
    String currentPassword,
    String phoneNumber
) {
    public UpdateProfileRequest(String firstName, String lastName, String email) {
        this(firstName, lastName, email, null, null);
    }

    public UpdateProfileRequest(String firstName, String lastName, String email, String currentPassword) {
        this(firstName, lastName, email, currentPassword, null);
    }
}
