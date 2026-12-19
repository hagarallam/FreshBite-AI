# Contract: Customer Account and Staff Reset Routes (F6, F7)

**Spec**: [../spec.md](../spec.md) | **Research**: [../research.md](../research.md)

Every POST needs the CSRF token (`_csrf` field, or the `X-CSRF-TOKEN` header from the page's meta
tags for fetch). Without it → 403 friendly page and nothing changes. A **fetch** request carries
`X-Requested-With: fetch` and `Accept: application/json`. A plain request gets a page or a **303**
redirect; no redirect ever contains `#`.

Access columns: **V** visitor, **C** logged-in customer, **S** staff. "→ login" means 303/302 to
`/login` (the request is saved for after login if it is a non-fetch `GET /account/**`).

## Customer pages (site chain, R1)

| Route | V | C | S | Plain result | Fetch result |
|---|---|---|---|---|---|
| `GET /signup?from=` | page | 303 `/account` | 403 | Sign-up form | — |
| `POST /signup` | ✓ | 303 `/account` | 403 | Valid → account created, logged in, 303 to `from` target (R7). Invalid → 200 form with errors under fields, typed values kept except password | — |
| `GET /login?from=` | page | 303 `/account` | 403 | Login form; shows the last refusal message and typed email once | — |
| `POST /login` (`email`, `password`) | ✓ | ✓ | ✓ | Success → 303 to the saved request, else `from` target, else `/`. Wrong → 303 `/login` with "Wrong email or password.". Locked → 303 `/login` with "Too many attempts. Try again in 15 minutes." | — |
| `POST /logout` | 303 `/` | 303 `/` | 303 `/` | Session ended (cart emptied); staff normally use `/admin/logout` | — |
| `GET /account` | → login | page | 403 | Email (read only), form for name, mobile, default address; "Your details are saved." once after a plain save | — |
| `POST /account` | → login | ✓ | 403 | Valid → 303 `/account` + flash message. Invalid → 200 with errors, typed values kept | 200 `{"saved":true,"message":"Your details are saved.","name":…,"mobile":"+9715…","defaultAddress":…}` · invalid → 422 `{"fieldErrors":{"name":…,"mobile":…,"defaultAddress":…}}` · not logged in → 401 |
| `GET /account/orders?page=` | → login | page | 403 | 10 rows, pager "Page 2 of 3", or "You have no orders yet." + menu link | — |
| `GET /account/orders/{orderNumber}` | → login | page or 404 | 403 | Own order → details; anything else → "Order not found." 404 | — |
| `GET /account/new-password` | → login | page (only while a new password is needed; otherwise 303 `/account`) | 403 | Form with one password field | — |
| `POST /account/new-password` | → login | ✓ | 403 | Valid → 303 to the remembered target or `/`. Invalid → 200 with the message | — |
| `GET /checkout` (existing) | ✓ | ✓ | ✓ (as a guest) | Visitor: the line "Have an account? Log in" (`/login?from=/checkout`) above the form. Customer: form filled from the account, no line | — |
| `POST /checkout` (existing) | guest order | order linked to the account | guest order | unchanged answers | unchanged JSON |

Note on staff and public pages: `/`, `/cart`, `/checkout`, `/orders/{publicId}` and the payment
pages stay public for everyone, staff included, exactly as today. Only `/signup`, `/login`
(GET) and `/account/**` refuse a staff session with 403.

### While a new password must be chosen (R5)

| Request | Result |
|---|---|
| `GET`/`POST /account/new-password`, `POST /logout`, static files, `/error` | allowed |
| any other page request | 303 `/account/new-password` |
| any other fetch request (cart, checkout, account save) | 409 `{"redirect":"/account/new-password"}` |
| any request after the temporary password expired | session ended; page → 303 `/login`; fetch → 401 |

### After a staff reset (R4)

Any request from another session of that account: the session is ended and the request is handled
as a visitor (public page → shown as a visitor; account page → login).

## Staff reset (staff chain, ADMIN; R13)

| Route | Plain result | Fetch result |
|---|---|---|
| `GET /admin/customers/reset` | Email form | — |
| `POST /admin/customers/reset/lookup` (`email`) | Found → 200 question page "Reset the password for sara@example.com?" with a Yes form and a No link. Not found → 200 form with "No customer account has this email." | 200 `{"found":true,"email":"sara@example.com","question":"Reset the password for sara@example.com?"}` · 200 `{"found":false,"message":"No customer account has this email."}` |
| `POST /admin/customers/reset` (`email`) | 303 `/admin/customers/reset/done` with the one-time text; unknown email → 200 form with the not-found message | 200 `{"reset":true,"message":"Temporary password for … works for 24 hours."}` · unknown → 404 `{"found":false,"message":…}` |
| `GET /admin/customers/reset/done` | Shows the one-time text if present, else 303 `/admin/customers/reset` | — |

All staff reset answers carry `Cache-Control: no-store`. Visitor → staff login (fetch 401);
customer → 403, as every `/admin` route (F5).

## JSON rules

- Answers never contain stack traces, SQL, password hashes, ids, mobiles or addresses other than
  the customer's own values just saved.
- The temporary password appears only in the one reset answer, never in any log.

## Screen text not in the requirements

Headings, labels and buttons that are not user-facing *messages*. Listed so the product owner can
change any of them before implementation:

| Where | Text |
|---|---|
| Header (visitor) | "Log in", "Sign up"; below 640 px inside "Account" |
| Header (customer) | "My orders", "My account", "Log out"; below 640 px inside "Account" |
| Sign-up page | Title "Create your account"; labels "Name", "Email", "UAE mobile", "Password", "Default delivery address (optional)"; hint under password "10 to 64 characters, with at least one letter and one number"; button "Create account"; line "Already have an account? Log in" |
| Login page | Title "Log in"; labels "Email", "Password"; button "Log in"; line "New here? Sign up" |
| My account | Title "My account"; "Email" shown as text; button "Save details" |
| My orders | Title "My orders"; column headings "Order", "Placed", "Items", "Total", "Status", "Payment"; "3 items" / "1 item"; pager "Previous", "Next", "Page 2 of 3" |
| Account order page | Title "Order FB-0012"; link "Back to My orders" |
| Choose a new password | Label "New password"; button "Save password" |
| Staff header | New link "Customer passwords" |
| Staff reset page | Title "Reset customer password"; label "Customer email"; button "Find account"; question buttons "Yes" / "No" |
