# Assistant UI review at 1de008b — 2 December 2026

Read-only source and direct raw-image review. No repository edits, tests,
Gradle/native execution, network, private key or secrets operations.

- **Real defect:** `assistant-entry-light-en.png` visibly clips the long example
  hint in its single-line EditText. Minimal correction is a short valid example
  command (`find contact Dana` / `חפש איש קשר דוד`) plus the complete instruction
  in the accessible description. Verify native TextPaint width versus actual
  EditText content width, including compound padding, at 320dp/font1.3; do not
  reduce type size or remove single-line/privacy protections to hide clipping.
- **Prior review erratum required:** the original English confirmation screenshot
  `assistant-confirmation-cancel-light-en.png`, SHA256
  `24c02b1589f795643756f311a5123b786155f8184b32723df6f924a0690008ed`,
  exactly matches the retained manifest but DOES show distinct CANCEL and CALL
  labels. Approximate visible ink bounds CANCEL x205–312 / CALL x352–419 leave
  about40px gap. No joined labels or overlap is visible. Root should inspect the
  exact image and record an additive erratum, preserving the original review.
  Do not alter confirmation buttons/handlers solely for this false finding.
- **Real evidence gap:** unsupported-response screenshot contains the submitted
  input and shortcut controls while the actual response remains below viewport.
  The native case calls capture immediately after query without scrolling the
  response into view. Reveal the response TextView, then require the existing
  strict geometry(view) check before capture. It already verifies full stable
  physical/global/native AX bounds plus active focused native window identity;
  48dp applies separately to actual tap(), so response text needs no fake button
  sizing. A new visibility proof field/strict gate requirement is an optional
  additive improvement; do not weaken current unsupported/no-call assertions.

All original sensitive confirmation generation/ownership/live-window/permission
checks and real native touch geometry must remain intact. Actual new native and
full visual approval remain pending the permanent-key CI setup.
