---
name: freshbite-feature
description: Checklist for building, extending or fixing any FreshBite feature (F1-F8). Load it whenever you are asked to build, add, change, extend or fix a FreshBite feature, page, rule or bug, before planning or editing any code.
---

# Build or fix a FreshBite feature

Follow these steps in order. Do not skip a step.

1. **Find the feature.** Find the feature (F1-F8) in `docs/REQUIREMENTS.md` and read all of it:
   what the user can do, rules, "When it goes wrong", example and "Not included". If the request
   is not covered there, stop and ask the product owner.
2. **Plan first.** Write a short plan (files to change, rules, tests) and wait for approval before
   editing anything.
3. **Build small.** Make the smallest change that does the job. Business rules go in a
   `*Service` class, never in a controller or a template.
4. **Security pass.**
   - Validate every input on the server, not only in the page.
   - Decide who may see each new page (visitor, customer, staff) and enforce it on the server.
   - Never trust prices or totals from the browser: read them from the database.
   - Secrets only from environment variables, never in code or config files.
5. **Experience.** Every new page follows UI-1 to UI-15 and `docs/DESIGN.md`: premium look,
   every state designed (empty, loading, error, success, sold out), clean front-end code (tokens
   only, semantic HTML, no inline styles). Check it at phone and desktop width.
6. **Tests.** Cover the happy path, each rule, each "When it goes wrong" line, at least 2 edge
   cases and 1 wrong input. For admin pages, prove a non-admin is refused.
7. **Run the build.** Run `mvnw verify` and report the real numbers from the summary line (tests
   run, failures, errors, skipped). Never claim a test passed without running it.
8. **Explain.** Say in plain language what changed, where, and how to try it.
