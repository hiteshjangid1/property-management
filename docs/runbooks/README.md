# Runbooks

Operational runbooks for the Phase 7 hardening and go-live checklist. Each runbook is written so
an on-call engineer can execute it without reading the delivery plan. Record the date, operator,
evidence link and outcome in the go-live tracker after every run.

| Runbook | When | Owner |
| --- | --- | --- |
| [On-call and incident response](on-call.md) | Continuous, from pilot start | Engineering lead |
| [Security penetration test](security-penetration-test.md) | Before pilot, then annually | Security lead |
| [DPDP compliance review](dpdp-compliance.md) | Before pilot and on any new data use | DPO |
| [Disaster-recovery drill](disaster-recovery-drill.md) | Before pilot, then quarterly | Platform lead |
| [Backup and restore](backup-restore.md) | Daily automated, monthly restore test | Platform lead |
| [Load test](load-test.md) | Before pilot and after capacity changes | Engineering lead |
| [Accessibility audit](accessibility-audit.md) | Before pilot and on major UI releases | Product lead |
| [Data migration dry run](data-migration.md) | Two rehearsals before cutover | Migration lead |
| [Staff training](staff-training.md) | Two weeks before pilot | Operations lead |
| [Pilot launch and exit](pilot-launch.md) | Pilot month | Operations lead |

## Phase 7 exit criteria

- Pilot property is live for one calendar month on the production-like environment.
- Daily reconciliation is completed with zero unexplained differences for the full month.
- No P1 incidents in the pilot month; every P2 has a root cause and a fix.
- Pen-test criticals and highs are closed; mediums have owners and dates.
- A restore from backup has been proven within the RTO.
- Load test meets the response-time and error-rate targets below.
