# Pilot launch and exit

## Pilot shape

- One property, up to 100 units, real tenants and owners, production-like infrastructure.
- Integrations start disabled: dummy gateway, WhatsApp off, e-sign/e-stamp dummy adapters.
- Manual receipts remain first-class; the gateway is enabled only after reconciliation is proven.

## Launch checklist

- [ ] Pen-test criticals/highs closed and retested.
- [ ] DPDP review signed off; privacy notice and grievance route published.
- [ ] DR drill met the RTO; a restore from backup is proven.
- [ ] Load test met the targets.
- [ ] Accessibility criticals/serious closed.
- [ ] Two clean data-migration rehearsals and a signed-off cutover.
- [ ] Staff trained and exercises signed off.
- [ ] On-call rota, escalation contacts and status page live.
- [ ] Backups, monitoring, alerts and log retention verified.
- [ ] Rollback plan and legacy read-only fallback agreed.

## Daily operating rhythm

1. **Morning:** check health, overnight jobs, failed notifications and export jobs.
2. **Reconciliation:** match gateway/manual receipts to bank lines; record every difference and
   its resolution. Target: zero unexplained differences by end of day.
3. **Work orders:** clear SLA breaches and unassigned emergency/high work orders.
4. **Grievances:** check the overdue list; privacy items must stay inside 30 days.
5. **End of day:** snapshot the reconciliation result and any incident in the pilot log.

## Weekly review

- Reconciliation differences, incident counts, SLA breaches, overdue grievances.
- Owner and tenant feedback; top three friction points.
- Backup restore spot-check and capacity trend.

## Exit criteria

- One full calendar month live.
- Daily reconciliation completed every business day with zero unexplained differences.
- No P1 incidents; every P2 has a root-cause fix.
- Owner statements and at least one payout cycle completed.
- Sign-off from operations, finance, security and the DPO.
- A dated backlog of pilot improvements and the Phase 8 rollout plan.

## Rollback

If a P1 cannot be contained, freeze writes, restore the last verified backup, switch the pilot to
the legacy read-only extract, and communicate to tenants, owners and staff. Do not resume until
the root cause is fixed and the reconciliation is clean.
