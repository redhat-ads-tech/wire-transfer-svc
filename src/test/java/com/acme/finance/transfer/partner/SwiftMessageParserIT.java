package com.acme.finance.transfer.partner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONArray;
import org.json.JSONException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Failsafe IT for partner SWIFT XML → JSON conversion.
 *
 * <p>The Lightwell-remediated {@code org.json:json:20220320.0.0.rhlw-00003}
 * hard-stops nesting deeper than 512 (CVE-2022-45688). These tests assert the
 * application boundary: realistic SWIFT envelopes still convert, while
 * pathological / unsafe partner input is rejected in a controlled way.
 */
class SwiftMessageParserIT {

    /** Realistic multi-block SWIFT envelope nesting (well under 512). */
    private static final int REALISTIC_DEPTH = 30;

    /** Compliance robustness probe depth; exceeds the library hard stop. */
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
    @DisplayName("pathological nesting is rejected with a controlled exception")
    void pathologicalNestingIsRejected() {
        String xml = SwiftMessageParser.nestedXml(PATHOLOGICAL_DEPTH, "stress");

        SwiftMessageParseException failure = assertThrows(
                SwiftMessageParseException.class,
                () -> parser.toJsonArray(xml));

        // Rejected by the application pre-scan before JSONML.parse is entered.
        assertTrue(failure.getMessage().contains("nesting depth"),
                "expected a depth-limit message, got: " + failure.getMessage());
        assertTrue(failure.getMessage().contains("512"),
                "expected the configured limit in the message");
    }

    @Test
    @DisplayName("nesting exactly at the library hard-stop is still handled safely")
    void nestingAtLimitDoesNotCrash() {
        // 512 levels is accepted by JSONML.parse; 513 is where the remediated
        // jar throws. Our pre-scan must agree and must not reject a legal doc.
        JSONArray atLimit = parser.toJsonArray(
                SwiftMessageParser.nestedXml(
                        SwiftMessageParser.MAX_NESTING_DEPTH, "edge"));
        assertNotNull(atLimit);
        assertEquals("e0", atLimit.getString(0));

        assertThrows(SwiftMessageParseException.class,
                () -> parser.toJsonArray(
                        SwiftMessageParser.nestedXml(
                                SwiftMessageParser.MAX_NESTING_DEPTH + 1,
                                "edge")));
    }

    @Test
    @DisplayName("depth pre-scan ignores comments, CDATA, PIs and self-closing tags")
    void depthScanIgnoresNonElementMarkup() {
        String xml = "<root a=\"1>2\">"
                + "<!-- <nested><in-comment/></nested> -->"
                + "<![CDATA[<also><not-nested/>]]>"
                + "<?pi <not-nested-either/>?>"
                + "<child/>"
                + "</root>";

        assertEquals(1, SwiftMessageParser.maxElementDepth(xml));
        JSONArray json = parser.toJsonArray(xml);
        assertNotNull(json);
        assertEquals("root", json.getString(0));
    }

    @Test
    @DisplayName("caller can tighten the depth limit below the library hard-stop")
    void customDepthLimitIsEnforced() {
        SwiftMessageParser strict = new SwiftMessageParser(8);

        assertTrue(strict.toJsonArray(
                SwiftMessageParser.nestedXml(8, "ok")).length() >= 1);
        assertThrows(SwiftMessageParseException.class,
                () -> strict.toJsonArray(SwiftMessageParser.nestedXml(9, "no")));
    }

    @Test
    @DisplayName("malformed XML still surfaces as a JSON-compatible exception")
    void malformedXmlIsWrapped() {
        JSONException failure = assertThrows(JSONException.class,
                () -> parser.toJsonArray("<a><b></a>"));
        assertNotNull(failure.getMessage());
    }

    @Test
    @DisplayName("blank partner input is rejected before parsing")
    void blankInputIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> parser.toJsonArray("   "));
        assertThrows(IllegalArgumentException.class,
                () -> parser.toJsonArray(null));
    }
}
