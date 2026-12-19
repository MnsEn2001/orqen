# Apexie matched benchmark — evidence protocol

**Status: live comparison not run.** This workspace has no signed-in Apexie billing
meter or authenticated Apexie profile; do not paste an API key into chat, CSV, or Git.
No cost savings, real cache rate, real request count, or quality delta is established.

- The [Apexie status page](https://apexie.online/status) lists `gpt-6.2-astra`.
  The [Apexie API example](https://apexie.online/th) uses OpenAI-style Chat
  Completions at `https://api.apexie.online/v1`. [Apexie terms](https://apexie.online/terms)
  describe separate PAYG input/cache/output categories but are not a quote for a particular
  account/model. Do not substitute OpenAI rates or assume optional cache fields work.
- Install each build in separate isolated Android test data (or restore the same fixture
  and reset only benchmark data between runs). Use the same Apexie account tier, exact model,
  settings, reasoning, scope, network, device, and fixture snapshot. Use disposable fixtures
  without private data or credentials; maintain permissions and verification requirements.
- Run paired workloads: general chat, exact single-file edit, multi-file edit, feature,
  large repository analysis, build repair with known failing test, and resume after exiting
  the app. Compare cold and warm continuations separately. Alternate baseline/candidate order;
  do not run both at once. Repeat at least three paired trials per workload/cohort before a
  directional claim; more pairs and a paired uncertainty interval are needed for a strong claim.
- Use deterministic fixture checks, exact diffs, successful build/test requirements, and a
  blind Thai response rubric. Record failures and retries; `actual_usd` includes any charge
  attributable to unsuccessful calls during the attempt. Mark blank if provider billing data
  does not let you reconcile actual charges. Never fill actual cost with an estimate; zero must
  be an observed zero. Capture physical requests separately from tool calls.
- Fill `tools/benchmarks/apexie_template.csv`; `cache_measured_input` includes only requests
  reporting both total input and cache-read usage. `cache_read` is their cached subset.
  Aggregate with `python3 tools/benchmarks/apexie_ab.py report.csv --candidate 1.1.92`.
  Actual verified-task cost is total actual charge / verified completions; no percentage
  is shown for unavailable bills or when candidate completions are worse. Review qualitative
  results and reproducibility separately; this script does not prove equivalence by itself.
- The same benchmark can compare stable catalogue versus dynamic groups with otherwise
  identical settings; do not adopt a winner based on guessed cache savings. Offline wire
  replay checks prefix, redaction and counter logic, not provider costs or physical audio.


## Three-way 1.1.93 comparison
Use the same pair ID, workload and cohort for *each* of 1.1.91, 1.1.92 and 1.1.93, with
rotated test order. Run `python3 tools/benchmarks/apexie_ab.py report.csv --baseline 1.1.91 --reference 1.1.92 --candidate 1.1.93`.
Missing actual charges remain unknown. The explicit Stable Tool Catalog switch in 1.1.93
is off by default; a comparison against dynamic groups is a separate, similarly matched
run with no other settings changed.
