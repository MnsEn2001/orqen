# Managed recovery plan and latest activity

Project → AI Status has four sections: AI Plan, Activity, Problems, and Recovery.
The main work plan remains authoritative for the requested work and retains completed steps.
Recovery is separate: it shows an actual failure, the diagnosis/fix/recheck steps,
and the observed outcome in the original chat. Scrolling the Activity tab does not
change or reorder history. The new header shows the latest genuinely running tool
when there is one, otherwise the real time of the most recent receipt.

The Managed runtime waits for a concrete repair_plan before allowing edits after
a recorded failure. Read-only investigation remains available. The ordinary
work-plan gate, scope checks, local file safety and approval policy still apply.
A successful unrelated check cannot settle a recovery incident. A successful
same-file edit retry establishes only that filesystem operation; a same-target
syntax check or local headless Godot pass establishes only its own verification
scope. Repeated unsuccessful repair attempts are bounded. On interruption the
saved incident and the existing plan can be resumed without redoing completed
work. Checkpoint files and recovery receipts contain bounded, redacted data.

Provider account outages, missing approvals, external builders, native CLI
operations and browser/MCP execution are not converted into project repair
operations. They keep their original checks and recovery rules.
