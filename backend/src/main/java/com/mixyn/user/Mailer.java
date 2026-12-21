package com.mixyn.user;

/** Sends the app's few emails. */
public interface Mailer {

    /** Whether there is an account to send from. */
    boolean enabled();

    /** Sends in the background, so an answer takes as long for an unknown email as for a known one. */
    void send(String to, String subject, String text);
}
