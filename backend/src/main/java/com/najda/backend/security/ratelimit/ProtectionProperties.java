package com.najda.backend.security.ratelimit;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** How much the system accepts before it treats the traffic as an attack ({@code najda.protection.*}). */
@Validated
@ConfigurationProperties(prefix = "najda.protection")
public record ProtectionProperties(
        /** The header in which a trusted proxy reports the visitor's address; empty when the server sees it itself. */
        @DefaultValue("") String clientIpHeader,
        /** High on purpose: a whole control room, or a mobile network, can share one address. */
        @DefaultValue("1200") @Positive int requestsPerMinutePerAddress,
        @DefaultValue("120") @Positive int changesPerMinutePerUser,
        /** Accounts and emailed codes in the whole system, however many addresses the requests come from. */
        @DefaultValue("100") @Positive int newAccountsPerHour,
        @DefaultValue("100") @Positive int signupCodesPerHour
) {
}
