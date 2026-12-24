---
name: freshbite-review
description: Plain-language review of a FreshBite change for a non-programmer product owner. Load it whenever you are asked to review, check, approve or sign off a FreshBite change, branch, commit or pull request.
---

# Review a FreshBite change

**Purpose:** a plain-language review of a FreshBite change for a non-programmer product owner.
Use simple words; explain any technical term you cannot avoid.

## Steps
1. **Changed files.** List every changed file with one sentence on what changed in it.
2. **Scope.** Find the feature (F1-F8) in `docs/REQUIREMENTS.md` and flag anything outside its
   scope, including items in its "Not included" list.
3. **Rules.** For each rule of the feature, say where it is enforced (file and class) and which
   test proves it. Flag every rule with no test.
4. **Security pass.**
   - Every input is validated on the server.
   - Who may open each new page (visitor, customer, staff) is enforced on the server.
   - Prices and totals come from the database, never from the browser.
   - No secrets in code or config files.
   - No card data anywhere.
   - No personal data in exports (CSV) or logs.
5. **Tests and safety switches.** Flag any deleted, skipped or disabled test, any weakened
   assertion, and any disabled security (CSRF, role checks, ownership checks).
6. **Build.** Run `mvnw verify` and quote the real summary line (tests run, failures, errors,
   skipped).
7. **Experience pass.** Does each new or changed page meet UI-1 to UI-15 and `docs/DESIGN.md`
   (tokens only, every state designed, works at phone and desktop width, keyboard and labels)?

## Output
- A short table: check, result (OK / problem), evidence (file, test or command output).
- A **go / no-go** recommendation with the reasons, problems listed first.
