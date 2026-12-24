package com.freshbite.config;

import java.util.List;

/** The prod profile was started without one or more required environment variables (names only, never values). */
public class MissingEnvironmentException extends IllegalStateException {

    private final List<String> missing;

    public MissingEnvironmentException(List<String> missing) {
        super("FreshBite cannot start in the prod profile. Missing environment variables: "
                + String.join(", ", missing) + ". Set them in the cloud provider's settings "
                + "(docs/ENVIRONMENT.md lists every variable).");
        this.missing = List.copyOf(missing);
    }

    public List<String> missing() {
        return missing;
    }
}
