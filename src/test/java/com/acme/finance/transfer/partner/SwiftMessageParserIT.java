package com.acme.finance.transfer.partner;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONArray;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Failsafe IT for partner SWIFT XML → JSON conversion.
 *
 * <p>Baseline (upstream {@code org.json:json:20220320}): both tests pass.
 * After Renovate bumps to {@code 20220320.0.0.rhlw-00003}, the pathological
 * depth test fails with {@code JSONException: Maximum nesting depth of 512
 * reached}. That red {@code build-pull-request} is the adapt-plan junction
 * input — the agent must adapt parser boundary handling and this suite under
 * {@code src/main} / {@code src/test} only (never {@code pom.xml}).
 */
class SwiftMessageParserIT {

    /** Realistic multi-block SWIFT envelope nesting (well under 512). */
    private static final int REALISTIC_DEPTH = 30;

    /**
     * Compliance "parser robustness" probe — intentionally asserts unsafe
     * depth must still parse. Passes on upstream; fails on the Lightwell
     * remediated jar (depth hard-stop at 512).
     */
    private static final int PATHOLOGICAL_DEPTH = 600;

    private final SwiftMessageParser parser = new SwiftMessageParser();

    @Test
    @DisplayName("realistic SWIFT envelope (~30 levels) converts to JSONML")
    void realisticSwiftEnvelopeParses() throws Exception {
        String xml = SwiftMessageParser.nestedXml(
                REALISTIC_DEPTH,
                "USD|25000.00|ACME-1234-5678-9012");

        JSONArray json = parser.toJsonArray(xml);

        assertNotNull(json);
        assertTrue(json.length() >= 1);
        assertEquals("e0", json.getString(0));
    }

    @Test
    @DisplayName("pathological nesting still parses (compliance robustness)")
    void pathologicalNestingStillParses() {
        String xml = SwiftMessageParser.nestedXml(PATHOLOGICAL_DEPTH, "stress");

        // Intentionally asserts pre-hardening behaviour. The rhlw jar throws
        // JSONException at depth 512 — adapt-plan should replace this with a
        // negative test that expects rejection, plus a graceful app boundary.
        JSONArray json = assertDoesNotThrow(() -> parser.toJsonArray(xml));
        assertNotNull(json);
        assertEquals("e0", json.getString(0));
    }
}
