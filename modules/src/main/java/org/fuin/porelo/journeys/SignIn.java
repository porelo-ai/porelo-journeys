package org.fuin.porelo.journeys;

import java.util.Arrays;
import java.util.Optional;

/** How Claude Code can be signed in. The two kinds are paid, renewed, and stored differently. */
enum SignIn {

    /** A key of the Claude API, paid by use. It does not end by itself. */
    API_KEY("an API key", "api-key"),

    /** A Claude subscription, signed in through the browser. Porelo does not take it over: a copy cannot be renewed. */
    SUBSCRIPTION("a subscription", "oauth");

    private final String words;

    private final String vaultType;

    SignIn(String words, String vaultType) {
        this.words = words;
        this.vaultType = vaultType;
    }

    /** What the vault calls it. */
    String vaultType() {
        return vaultType;
    }

    /** The kind that a journey names with these words. */
    static Optional<SignIn> of(String words) {
        return Arrays.stream(values()).filter(kind -> kind.words.equals(words)).findFirst();
    }

    /** As in a journey. */
    @Override
    public String toString() {
        return words;
    }
}
