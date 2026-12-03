# Accessibility audit

Target: WCAG 2.2 level AA for every staff and portal screen.

## Checklist

1. **Perceivable**
   - Text contrast at least 4.5:1 (3:1 for large text and UI components).
   - Every image and icon has a text alternative; decorative images are hidden from assistive
     technology.
   - Colour is never the only signal for status (overdue, failed, paid).
   - Content reflows at 320 CSS px and 400% zoom without loss of function.
2. **Operable**
   - Every action is reachable and operable by keyboard; focus order matches the visual order.
   - A visible focus indicator is present on every interactive element.
   - No keyboard traps; modals return focus to the trigger.
   - Touch targets are at least 24x24 CSS px.
   - Motion can be paused; no content flashes more than three times per second.
3. **Understandable**
   - Form fields have persistent labels, hints and programmatic error associations.
   - Errors identify the field and describe the fix in plain language.
   - Consistent navigation and identification across pages.
   - Money, dates and Indian digit grouping are announced correctly.
4. **Robust**
   - Valid, unique ids; correct landmarks and heading hierarchy.
   - Custom widgets expose name, role, value and state.
   - Works with NVDA + Chrome and VoiceOver + Safari.

## How to test

- Automated scan (axe DevTools or Lighthouse) on every primary screen; record violations.
- Manual keyboard-only pass of login, property list, lease detail, rent run, receipt entry,
  work-order triage, vendor quote, owner statement and grievance.
- Screen-reader pass of the same flows.
- Test at 200% and 400% zoom and with a mobile viewport.

## Exit criteria

- Zero critical or serious automated violations.
- Every manual finding has a ticket, owner and date.
- Re-test confirms fixes before pilot.
