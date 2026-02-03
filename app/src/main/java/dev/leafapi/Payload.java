package dev.leafapi;

/**
 * Parsed payload sent by the client.
 */
public class Payload {
    public final String token;

    public Payload(String token) {
        this.token = token;
    }
}
