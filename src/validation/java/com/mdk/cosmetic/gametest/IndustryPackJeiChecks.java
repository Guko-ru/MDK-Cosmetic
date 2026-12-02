package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import org.slf4j.LoggerFactory;

/** Verifies the same live JEI categories on both full Create clients. */
final class IndustryPackJeiChecks {
    private IndustryPackJeiChecks() {}

    static void run(LegacyClientContext context, LanClientFixture fixture, String role) {
        if (!"industry".equals(System.getenv("MDK_CREATE_PAIR"))) return;
        fixture.await(context, role + " receives the real Create-pack JEI registry", 90,
                mc -> ExchangeJeiProbe.runtime != null);
        context.runOnClient(mc -> WikiJeiClientTest.verifyIndustry(ExchangeJeiProbe.runtime));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CREATE_INDUSTRY_JEI_OK {}", role);
    }
}
