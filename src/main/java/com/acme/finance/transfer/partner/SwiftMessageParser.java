package com.acme.finance.transfer.partner;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONML;

/**
 * Converts partner-bank SWIFT XML envelopes to JSON for internal logging
 * and settlement hand-off.
 *
 * <p>Uses {@link JSONML} from {@code org.json:json}. Lightwell remediates
 * CVE-2022-45688 with a nesting-depth hard stop; application code and
 * {@code SwiftMessageParserIT} are the adapt-plan junction fixture when that
 * behavioral change lands.
 */
public class SwiftMessageParser {

    /**
     * Parse a SWIFT / partner XML document into JSONML array form.
     *
     * @param xml partner message body
     * @return JSONML {@link JSONArray}
     * @throws JSONException if the XML is invalid or (on remediated jars)
     *         exceeds the library nesting limit
     * @throws IllegalArgumentException if {@code xml} is null or blank
     */
    public JSONArray toJsonArray(String xml) throws JSONException {
        if (xml == null || xml.trim().isEmpty()) {
            throw new IllegalArgumentException("swift xml message is required");
        }
        return JSONML.toJSONArray(xml);
    }

    /**
     * Build a nested XML document of the given element depth (for tests and
     * resilience probes). Depth 1 is {@code <e0>payload</e0>}.
     */
    public static String nestedXml(int depth, String payload) {
        if (depth < 1) {
            throw new IllegalArgumentException("depth must be >= 1");
        }
        String body = payload == null ? "" : payload;
        StringBuilder sb = new StringBuilder(depth * 16 + body.length());
        for (int i = 0; i < depth; i++) {
            sb.append('<').append('e').append(i).append('>');
        }
        sb.append(body);
        for (int i = depth - 1; i >= 0; i--) {
            sb.append("</").append('e').append(i).append('>');
        }
        return sb.toString();
    }
}
