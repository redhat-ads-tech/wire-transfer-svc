# Remediation / adapt notes

## Context

- Advisory: `RHLW-2026-332401` / `CVE-2022-45688` (`org.json:json` XML/JSON
  nesting DoS).
- Renovate MR !1 bumps `org.json:json` `20220320` →
  `20220320.0.0.rhlw-00003`. The remediated jar hard-stops
  `JSONML.parse` at depth 512, which broke
  `SwiftMessageParserIT.pathologicalNestingStillParses` and the
  regression scan.
- `pom.xml` is intentionally **not** modified here; the dependency bump stays
  Renovate-owned.

## What changed

### `SwiftMessageParser` (production boundary)

- Added `SwiftMessageParseException`, a `JSONException` subtype so existing
  JSON-aware callers stay source/binary compatible while first-party code can
  catch a typed application failure.
- Added bounded parsing around the `JSONML.toJSONArray` sink:
  - `MAX_XML_CHARS = 256 KiB` message-size limit.
  - `MAX_NESTING_DEPTH = 512` application pre-scan, matching the remediated
    library hard-stop. A lightweight scanner skips comments, CDATA,
    processing instructions, declarations and self-closing tags so they are
    not mistaken for element nesting.
  - All `JSONException` / unexpected `RuntimeException` from `JSONML` are
    wrapped with the original cause, so the caller never sees a raw library
    parse blow-up.
- Added `SwiftMessageParser(int maxNestingDepth)` so individual flows can
        tighten the limit without waiting for a library release.

### `TransactionAction` (internal caller)

- `execute` now treats `request.getParameter("swiftMessage")` as untrusted.
- Catches `SwiftMessageParseException`, logs a warning and returns the Struts
  `error` forward with a controlled `errorMessage` instead of passing the
  parse exception up the stack. The rest of the transaction continues only
  when no partner message is present.

### `SwiftMessageParserIT` (tests)

- `pathologicalNestingStillParses` → `pathologicalNestingIsRejected`:
  expects a `SwiftMessageParseException` whose message reports the depth
  limit, and verifies the 600-level document is rejected before `JSONML.parse`
  runs.
- Added coverage for:
  - exactly 512 levels accepted and 513 rejected (boundary agreement with the
    remediated jar),
  - comment / CDATA / PI / self-closing tags not inflating the depth scan,
  - a tighter per-instance depth limit,
  - malformed XML surfacing as a JSON-compatible exception,
  - blank/null input rejected with `IllegalArgumentException`.
- Realistic 30-level SWIFT envelope test is unchanged and still green.

## Verification

- `mvn -B verify`:
  - unit tests: 5/5 passed,
  - integration tests (`*IT`): 12/12 passed (7 `SwiftMessageParserIT` +
    5 `AccountDAOIT`),
  - `BUILD SUCCESS`.
- `rgctl update` re-indexed after the source changes.

## Residual risk / follow-up

- The pre-scan is deliberately non-validating; malformed documents are still
  handed to `JSONML.toJSONArray` so the library produces the canonical syntax
  error. Any parser edge case the pre-scan misses is still caught and wrapped
  at the sink.
- The size/depth constants are application policy. If partner contracts
  require larger or deeper messages, raise them explicitly and re-run the IT
  boundary test.