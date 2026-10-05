# INPUT-04 — Independent review PASS

Both domains share InputWorkspaceController and InputDiagnostic: malformed syntax is Parse Error; readable source with missing/invalid typed fields or domain constraints is Validation Error; nonfatal graph anomalies are Warning. Conversion is explicitly shown as input format → JSON; normalized preview is readonly. Editing source, changing format or domain parameters clears the old preview and disables Apply/Run. An apply guard re-parses and validates immediately before delivering data, leaving invalid drafts open without updating committed state.

Hardening: bounded 2 MB UTF-8 reads (malformed encoding rejected), strict JSON with maximum nesting 64, integral 32-bit values, secure XML without DOCTYPE/entities/external DTD/schema/XInclude, unique identifiers, graph endpoint/isolation checks, CPU timeline overflow guard. CSV handles single-line quoted names and export escapes commas/quotes while preserving ordinary output. Priority accepts the full signed int range; no invented numeric priority policy. Input formats moved to left configuration; file mode preview readonly, manual mode editable.

Verification: InputHardeningValidationRunner — 16 checks PASS. AdvancedInputUiValidationRunner — 30 checks PASS including stale normalized preview rejection, error taxonomy and real file loading + Apply. Runtime source and diff reviewed. BLOCKER none; MAJOR none; MINOR existing demo/canvas limits documented. GO.

INPUT-04 REVIEW: PASS — INPUT-05 MAY START
