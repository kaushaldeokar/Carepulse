package com.carepulse.channel;

/** Decrypted contact data. Only ever built inside a channel adapter at send time; never logged or persisted. */
public record Contact(String patientRef, String firstName, String lastName, String email, String phone) {
    @Override
    public String toString() {
        return "Contact[" + patientRef + "]";
    }
}
