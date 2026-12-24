package com.freshbite.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * Prints the prod profile's "missing environment variables" refusal as a short "APPLICATION FAILED
 * TO START" report in the provider's log, without a stack trace (Lab 6.4).
 */
public class MissingEnvironmentFailureAnalyzer extends AbstractFailureAnalyzer<MissingEnvironmentException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingEnvironmentException cause) {
        return new FailureAnalysis(
                "The prod profile needs these environment variables, which are missing or empty: "
                        + String.join(", ", cause.missing()) + ".",
                "Add them in the cloud provider's settings for this environment (Azure: the slot's "
                        + "Environment variables; Railway: the service's Variables), then restart. "
                        + "docs/ENVIRONMENT.md lists every variable with an example.",
                cause);
    }
}
