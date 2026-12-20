package com.mixyn.user;

/** Checks the token Google gave the app and says who it belongs to. */
public interface GoogleVerifier {

    /** Who signed in: Google's id for them, their email (verified by Google) and name. */
    record Identity(String sub, String email, String name) {
    }

    /** Whether signing in with Google is set up (the client ID is known). */
    boolean enabled();

    /** The person behind the token; a 401 {@code invalid_google_token} if it is not a good one for Mixyn. */
    Identity verify(String idToken);
}
