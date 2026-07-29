# Web Accessibility Report

Status: **Automated and browser-interaction gates pass; human screen-reader smoke remains**

Verified: 2026-07-27

Scope: `apps/web` customer quote/portfolio and insurer operations overview/work queue, plus shared navigation, validation, responsive layout, and maker-checker interaction.

## Tooling

- Playwright 1.62.0, Chromium project.
- `@axe-core/playwright` 4.12.1.
- Testing Library/user-event through Vitest.
- Browser-driven keyboard, viewport, media-emulation, and overflow assertions.

## Automated results

Command:

```powershell
npm --prefix apps/web run test:a11y
```

Result: **7/7 passed**.

| Scenario | Result |
|---|---|
| Customer quote axe WCAG 2/2.1/2.2 AA scan | No serious or critical violations |
| Customer portfolio axe scan | No serious or critical violations |
| Operations overview axe scan | No serious or critical violations |
| Operations work queue axe scan | No serious or critical violations |
| 320px reflow with root text enlarged to 200% and reduced motion | No horizontal overflow; content remains available |
| **320px reflow at 200% text on every primary route** (quote, portfolio, operations overview, work queue) | No horizontal overflow on any route |
| Keyboard-opened mobile menu | Customer navigation becomes visible and operable |
| Forced-colors quote route | Primary action remains operable; no serious or critical axe violations |

Validation behavior is also covered by the E2E suite:

- empty quote submission focuses the error summary;
- each summary link focuses its invalid field;
- all controls retain visible labels;
- customer and workforce routes retain semantic headings and navigation landmarks.

## Accessibility defects found and fixed

1. Footer/meta contrast was increased from the original muted value.
2. Validation summary now receives focus and links to invalid fields.
3. The mobile/desktop logo and navigation no longer overlap or overflow.
4. Navigation list bullets were removed semantically and visually.
5. Forced-colors mode now preserves the high-contrast brand header and maps the dark explainer to system colors.
6. `body` no longer uses a scalable `rem` minimum width that doubled at enlarged text.
7. Grid children, native date/select controls, and quote highlights now shrink/wrap at 320px and 200% text.
8. Reduced-motion behavior is explicitly applied.
9. Review routes are role guarded; rejected duplicate votes use an alert and completed review actions are disabled.
10. Opaque policy references and server-owned product names forced horizontal scroll on the portfolio at 320px with 200% text. `overflow-wrap: anywhere` is applied to headings, definition terms, and reference text, because unlike `break-word` it reduces the intrinsic min-content width. Reflow is now asserted on every primary route rather than the quote form alone.

## Evidence

- `docs/evidence/web/customer-quote-360.png`
- `docs/evidence/web/customer-quote-desktop.png`
- `docs/evidence/web/operations-overview-desktop.png`
- `docs/evidence/web/operations-work-items-desktop.png`
- `docs/evidence/web/review-ready-maker.png`
- `docs/evidence/web/review-maker-pending.png`
- `docs/evidence/web/review-duplicate-maker-rejected.png`
- `docs/evidence/web/review-checker-approved.png`

## Manual/human checks still required

These cannot be honestly replaced by axe or DOM assertions:

- NVDA, JAWS, VoiceOver, or TalkBack smoke test of quote, timeline, denial/review, and operations queue;
- human review of announcement verbosity during polling and status transitions;
- touch-device smoke test on physical hardware;
- final brand/content/accessibility review by authorized reviewers.

Record assistive technology, browser, operating system, tester, date, defects, and outcomes when these checks occur.

## Gate conclusion

There are no known automated serious/critical accessibility violations or tested keyboard/reflow blockers. The app is suitable for hackathon demonstration with the explicit limitation that human screen-reader and physical-device evidence remains pending. This report is not production accessibility certification.
