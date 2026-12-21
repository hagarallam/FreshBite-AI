# Feature Specification: Customer Accounts and Order History (F6, F7)

**Feature Branch**: `004-customer-accounts` (spec directory name; no git branch was created)

**Created**: 2026-12-19

**Status**: Draft

> **Changed by 006** (specs/006-menu-search-and-login-checkout, approved C-4 and C-6, 2026-12-21):
> FR-024a is removed. Visitors never reach checkout, so the line "Have an account? Log in" is gone;
> instead the login page opened from checkout shows "Log in to place your order." and "New here?
> Create an account". Checkout takes name and mobile from the account and may save the address as
> the default address when the account has none ("Save as my default address").

**Input**: User description: "FreshBite customer accounts and order history: features F6 and F7 in
docs/REQUIREMENTS.md.
A visitor can sign up with name, email, UAE mobile, password and an optional default address,
then log in at /login and log out. Passwords are 10-64 characters with at least one letter and
one digit, stored only as a bcrypt hash. Five wrong passwords in a row lock the account for 15
minutes. Sessions end after 30 minutes without activity. Guest checkout stays available. A
logged-in customer gets checkout details filled in and can update them in their account.
"My orders" lists only that customer's orders placed while logged in, newest first, 10 per
page, and opens each one. A server-side ownership check means changing an id in the address bar
never shows another customer's order: it answers "Order not found." A customer account can never
reach staff pages. Use the exact messages from F6 and F7.
Out of scope: password reset by email, social login, order again."

**Source requirements**: `docs/REQUIREMENTS.md` section 2 (Who uses it: Customer), F6 (Customer
accounts), F7 (Order history), F3 (checkout filled in for a logged-in customer), R-1 (Money), R-2
(Mobile), R-5 (Price copied), R-7 (Time), R-8 (Order link), SEC-1 to SEC-4, SEC-6, SEC-7, PRI-1,
PRI-3, USE-1 to USE-3, UI-1 to UI-12, section 3.2 (Not in version 1) and section 7 (Data:
`customer` table; `customer_order` has an optional link to `customer`). Where this spec and the
requirements disagree, the requirements win.

**Builds on**: `specs/001-menu-and-cart` (the cart in the visitor's session),
`specs/002-checkout-and-payment` (checkout field rules and messages, order confirmation page,
customer status labels, "Order not found." page, private order link) and `specs/003-staff-admin`
(the ADMIN role and the "logged-in customer gets 403" rule designed there).

**Delivery note**: this spec covers two features. F6 (User Stories 1 to 4) is built and shipped
first as one change; F7 (User Stories 5 and 6) follows as a second change, as CLAUDE.md asks for
one feature per change. F7 cannot work without F6. The staff password reset (User Story 7) and the
"Choose a new password" step come last, as a third change, because they also touch the F5 staff
pages.

## Clarifications

### Session 2026-12-19

- Q: F6 gives no message for an email in the wrong format at sign-up. Which exact wording? → A:
  "Enter a valid email address." (FR-003). It is also shown for an empty email.
- Q: What does the customer see after saving their account details? → A: The note "Your details
  are saved." above the form (FR-026).
- Q: While a customer account is locked, do more login tries make the 15-minute lock last longer?
  → A: No. The lock always ends 15 minutes after the 5th wrong password; tries during the lock are
  not counted and never extend it, the same rule as the staff login (FR-014).
- Q: How do staff reset a customer's password in version 1? → A: A staff page (ADMIN role) where
  staff look up the account by email, confirm, and the site creates a random temporary password
  shown to staff once (User Story 7, FR-042 to FR-048). Needs adding to docs/REQUIREMENTS.md.
- Q: After a staff reset, must the customer choose their own new password at the next login? →
  A: Yes. After logging in with the temporary password they must choose a new password (F6 rule)
  before using any other page; the temporary password then stops working (FR-049 to FR-052).
- Q: Should a temporary password stop working if it is not used in time? → A: Yes, 24 hours after
  the reset. Logging in with it after that shows "Wrong email or password." and staff reset again
  (FR-052).
- Q: Should the checkout page show visitors a "Log in" link back to a filled-in checkout? → A:
  Yes. A small line "Have an account? Log in" above the checkout form; after login the customer
  returns to checkout with the cart kept and the form filled in. No "Sign up" link there
  (FR-024a).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Sign up and stay logged in (Priority: P1) — F6

A visitor creates an account with their name, email, UAE mobile, a password and, if they want, a
default delivery address. They are logged in straight away and their cart is kept.

**Why this priority**: regular customers retype their details on every order today (section 1).
Nothing else in F6 or F7 exists without an account.

**Independent Test**: sign up with the F6 example, then try every wrong value for each field and
an email that is already used, and check what was saved.

**Acceptance Scenarios**:

1. **Given** no account for `sara@example.com`, **When** a visitor signs up with name "Sara
   Hassan", email `sara@example.com`, mobile `0551234567`, password `Fresh2026bite` and no
   address, **Then** the account is created, they are logged in, and they return to the page they
   came from (the menu if none) (F6 example).
2. **Given** an account for `sara@example.com`, **When** someone signs up with
   `Sara@Example.com `, **Then** they see "An account with this email already exists. Log in
   instead." under the email field, with a link to the login page, and no second account is made.
3. **Given** the sign-up page, **When** the password is `fresh2026` (9 characters),
   `freshbitekitchen` (no digit), `2026202620` (no letter) or 65 characters long, **Then** they see
   "Use 10 to 64 characters with at least one letter and one number." and no account is made.
4. **Given** the sign-up page, **When** the name, mobile or address is wrong, **Then** they see
   the F3 message for that field: "Enter your name (2 to 80 characters).", "Enter a UAE mobile
   number, e.g. 0501234567 or +971501234567." or "Enter your delivery address (5 to 300
   characters).", and no account is made.
5. **Given** the sign-up page, **When** the email is not a valid email address (for example
   `sara@`, `sara.example.com` or empty), **Then** they see "Enter a valid email address." under the email field and no
   account is made.
6. **Given** several fields are wrong at once, **When** the visitor sends the form, **Then** every
   error appears under its own field, the first wrong field gets focus, everything they typed is
   kept except the password, and no account is made.
7. **Given** a visitor with 2 × Koshari in the cart, **When** they sign up, **Then** the cart
   still holds 2 × Koshari.
8. **Given** a successful sign-up, **When** the account is looked at in storage, **Then** the email
   is saved in lower case, the mobile in the form `+971551234567`, and the password only as a
   bcrypt hash.

---

### User Story 2 - Log in, log out, and lock after wrong passwords (Priority: P1) — F6

A customer logs in at `/login` with their email and password and logs out when they are done.
Five wrong passwords in a row lock the account for 15 minutes. A quiet session ends by itself after
30 minutes.

**Why this priority**: an account is only useful if its owner can get back in and nobody else
can.

**Independent Test**: log in with the right and wrong details, make 5 wrong tries, wait out the
lock (with a test clock), and leave a session idle for 30 minutes.

**Acceptance Scenarios**:

1. **Given** Sara's account, **When** she logs in at `/login` with ` SARA@example.com` and
   `Fresh2026bite`, **Then** she is logged in and returns to the page she asked for (the menu if
   none).
2. **Given** Sara's account, **When** someone logs in with her email and a wrong password, or
   with an email that has no account, **Then** they see "Wrong email or password." (the same
   message in both cases), the email they typed is kept and the password field is empty.
3. **Given** 4 wrong passwords in a row for Sara's account, **When** the 5th is also wrong,
   **Then** that try and every try in the next 15 minutes, even with the right password, show
   "Too many attempts. Try again in 15 minutes." and nobody is logged in.
4. **Given** Sara's account was locked, **When** 15 minutes have passed, **Then** the right
   password logs her in on the first try.
5. **Given** 3 wrong passwords for Sara's account, **When** she then logs in correctly, **Then**
   the count of wrong passwords starts again at 0.
6. **Given** Sara's account is locked, **When** another customer logs in to their own account,
   **Then** they are not affected; the lock is per account.
7. **Given** Sara is logged in, **When** she presses "Log out", **Then** her session ends, her cart
   is emptied, and opening "My orders" sends her to the login page.
8. **Given** Sara is logged in, **When** 30 minutes pass without any request from her, **Then** her
   session has ended and her next visit to an account page sends her to the login page.
9. **Given** a visitor with items in the cart, **When** they log in, **Then** the cart is kept.

---

### User Story 3 - Checkout already filled in; guest checkout still works (Priority: P1) — F6, F3

A logged-in customer opens checkout and finds their name, mobile and default address already in
the form. They can change them for this order only. Visitors without an account still check out
as guests, exactly as before.

**Why this priority**: not retyping details is the reason regular customers want an account
(section 1, F6 example).

**Independent Test**: as Sara, open checkout with and without a default address, change a field
and place an order; then place a guest order with no account.

**Acceptance Scenarios**:

1. **Given** Sara is logged in with default address "Villa 4, Al Barsha 1, Dubai", **When** she
   opens checkout, **Then** name "Sara Hassan", mobile `+971551234567` and that address are filled
   in, and the payment method starts on "Cash on delivery", as for guests (F3).
2. **Given** Sara has no default address, **When** she opens checkout, **Then** name and mobile are
   filled in and the address is empty.
3. **Given** Sara changes the address at checkout to "Office 12, JLT Cluster D, Dubai" and places
   the order, **Then** the order uses the new address and her account's default address is
   unchanged.
4. **Given** Sara is logged in, **When** she places a cash or card order, **Then** the order is
   linked to her account.
5. **Given** a visitor who is not logged in, **When** they check out, **Then** checkout works
   exactly as in F3 and F4, nothing is filled in, and the order is not linked to any account.
6. **Given** Sara changes a field at checkout to a wrong value, **When** she places the order,
   **Then** she sees the same F3 message as a guest and no order is created.
7. **Given** Sara is not logged in and has 2 × Koshari in the cart, **When** she presses "Log in"
   in the line "Have an account? Log in" above the checkout form and logs in, **Then** she is back
   on checkout with 2 × Koshari in the cart and her name, mobile and default address filled in.
8. **Given** a logged-in customer, **When** they open checkout, **Then** the line "Have an account?
   Log in" is not shown.

---

### User Story 4 - Update my details (Priority: P2) — F6

A logged-in customer opens "My account" and changes their name, mobile and default address.

**Why this priority**: details change (a new flat, a new number). Less urgent than signing up,
logging in and checking out, which already save the retyping.

**Independent Test**: change each field to a valid and a wrong value, and check the account, the
next checkout and past orders.

**Acceptance Scenarios**:

1. **Given** Sara is logged in, **When** she opens "My account", **Then** she sees her email (it
   cannot be changed) and a form with her name, mobile and default address.
2. **Given** that form, **When** she saves mobile `0507654321`, **Then** it is saved as `+971507654321`,
   she sees the note "Your details are saved." above the form, and her next checkout is filled in with it.
3. **Given** that form, **When** she empties the default address and saves, **Then** the account
   has no default address and her next checkout address is empty.
4. **Given** that form, **When** any field is wrong, **Then** she sees the F3 message under that
   field, nothing about the account changes, and what she typed stays in the form.
5. **Given** Sara placed order FB-0012 to "Villa 4, Al Barsha 1, Dubai", **When** she changes her
   default address, **Then** FB-0012 still shows "Villa 4, Al Barsha 1, Dubai".

---

### User Story 5 - See "My orders" (Priority: P2) — F7

A logged-in customer opens "My orders" and sees the orders they placed while logged in, newest
first, 10 per page.

**Why this priority**: customers want to check what they ordered and where it is, but this needs
F6 first, and every order already has its confirmation page and private link.

**Independent Test**: with Sara's 3 orders, 25 orders for another account and some guest orders
with Sara's mobile, open "My orders" and page through it.

**Acceptance Scenarios**:

1. **Given** Sara placed FB-0004, FB-0009 and FB-0012 while logged in, **When** she opens "My
   orders" at `/account/orders`, **Then** it lists FB-0012, FB-0009, FB-0004 in that order (F7
   example).
2. **Given** each listed order, **Then** its row shows the order number, the date placed as
   `18 Dec 2026, 13:30 Dubai time` (R-7), the number of items (the sum of the quantities: 2 ×
   Koshari + 1 × Basbousa is "3 items"), the total as `160.00 AED` (R-1), the status as a plain
   label (002: "Received", "Waiting for payment", "Being prepared", "On the way", "Delivered",
   "Cancelled") and "Paid" or "Not paid".
3. **Given** a card order of Sara's that was cancelled and never paid, **When** it is listed,
   **Then** its status reads "Payment failed".
4. **Given** a card order of Sara's that was paid and then cancelled, **When** it is listed,
   **Then** its status reads "Cancelled" and it is marked "Paid".
5. **Given** Sara has 25 orders, **When** she opens "My orders", **Then** page 1 shows the 10
   newest, page 2 the next 10, page 3 the last 5, with the current page number and links to the
   previous and next pages where they exist.
6. **Given** Sara placed a guest order (not logged in) with her own name and mobile, **When** she
   opens "My orders", **Then** that order is not listed, now or after she logs in later (F7).
7. **Given** Sara has no orders, **When** she opens "My orders", **Then** she sees "You have no
   orders yet." with a link to the menu.
8. **Given** a visitor who is not logged in, **When** they open `/account/orders`, **Then** they
   are sent to the customer login page, and after logging in they land on "My orders".

---

### User Story 6 - Open one of my orders, and only mine (Priority: P2) — F7, SEC-4

From "My orders", a customer opens any of their orders and sees its details and current status.
Changing the order in the address bar never shows someone else's order.

**Why this priority**: this is the privacy rule that makes order history safe to offer. It ships
with User Story 5.

**Independent Test**: as Sara, open her own order, then change the address to another customer's
order number, a guest order's number, an order number that does not exist and some junk, and
compare the answers.

**Acceptance Scenarios**:

1. **Given** Sara's order FB-0012, **When** she opens it from "My orders", **Then** she sees the
   order number, each line (copied name, quantity, copied unit price, line total), the total, the
   payment method, the status label, "Paid" or "Not paid", the time placed in Dubai time and the
   delivery details stored on that order.
2. **Given** order FB-0011 belongs to another customer, **When** Sara changes the address to open
   FB-0011, **Then** she sees "Order not found." with status 404, and nothing on the page shows
   that FB-0011 exists.
3. **Given** order FB-0010 is a guest order, an order number that does not exist, or a value that
   is not an order number, **When** Sara opens it in her account, **Then** she gets exactly the
   same "Order not found." page with status 404.
4. **Given** Sara's order FB-0012, **When** anyone opens its private link (R-8), **Then** the
   confirmation page still opens as in 002; a logged-in customer's order keeps its private link.
5. **Given** Sara's order moves from NEW to PREPARING in the staff pages, **When** she reloads the
   order, **Then** it reads "Being prepared".

---

### User Story 7 - Staff reset a customer's password (Priority: P3) — F6, F5

A customer who forgot their password phones the kitchen. Logged-in staff look up the account by
its email, confirm, and get a new temporary password to read out to the customer. The old password
stops working at once.

**Why this priority**: there is no reset by email in version 1 (section 3.2), so without this a
customer who forgets their password is stuck. It is rare, so it comes after the customer stories.

**Independent Test**: as staff, reset Sara's password while she is logged in on another device and
while her account is locked; then log in as Sara with the old and the new password.

**Acceptance Scenarios**:

1. **Given** staff are logged in and Sara's account exists, **When** staff enter
   `sara@example.com` on the staff "Reset customer password" page, **Then** they are asked "Reset
   the password for sara@example.com?" with "Yes" and "No".
2. **Given** staff answer "Yes", **Then** the site creates a new random temporary password that
   follows the F6 password rule, shows it to staff once, right after they answer "Yes", and from
   then on only the new password logs Sara in. Reloading that page never shows it again.
3. **Given** staff answer "No", **Then** nothing changes.
4. **Given** Sara is logged in on her phone, **When** staff reset her password, **Then** her
   session on the phone ends; her next request there is treated as not logged in.
5. **Given** Sara's account is locked after 5 wrong passwords, **When** staff reset her password,
   **Then** the lock and the count of wrong passwords are cleared and the new password works at once.
6. **Given** staff enter an email that has no account, **When** they look it up, **Then** they see
   "No customer account has this email." and nothing changes.
7. **Given** a visitor or a logged-in customer, **When** they open the reset page or send its form,
   **Then** they are refused like every other `/admin` page (F5).
8. **Given** staff reset Sara's password, **When** she logs in with the temporary password, **Then**
   she lands on "Choose a new password", and opening any other page (menu, cart, checkout, "My
   orders", "My account") brings her back there; only "Log out" also works.
9. **Given** that page, **When** Sara saves `Koshari2027home`, **Then** it becomes her password, the
   temporary password stops working, and she goes on to the page she asked for (the menu if none)
   with her cart kept.
10. **Given** that page, **When** Sara types a password that breaks the F6 rule, **Then** she sees
   "Use 10 to 64 characters with at least one letter and one number." and nothing changes.

---

### Edge Cases

- Email input: spaces before and after are removed and it is saved in lower case, so
  `Sara@Example.com` and `sara@example.com` are the same account at sign-up and at login.
- Two people sign up with the same email at the same moment: exactly one account is created; the
  other sees "An account with this email already exists. Log in instead."
- Password input is never trimmed or changed: spaces are part of the password. Letters of any
  alphabet count as a letter; only the digits 0 to 9 count as a number. Length is counted in
  characters: 10 and 64 are accepted, 9 and 65 are refused.
- The whole password counts: two passwords that differ only in their last character are
  different passwords, also when they use non-English letters.
- Name, mobile and address follow the checkout rules of 002 (FR-005 to FR-007): same accepted
  characters, same trimming, same messages; mobiles are saved as `+9715X` + 7 digits.
- The default address is optional: empty or only spaces means "no default address". Anything else
  must be 5 to 300 characters.
- Extra values sent with the sign-up or account form (for example a role, an email change or an
  account id) are ignored; a customer can never become staff or change another account.
- Sara's account was locked at 10:00 and someone tries wrong passwords at 10:05 and 10:14: the
  lock still ends at 10:15, and at 10:15 the right password logs her in.
- Staff reset a password and press the browser's Back or reload: the temporary password is not
  shown again and no second reset happens; staff reset again if it was lost.
- Two staff tabs reset the same account one after the other: the second reset wins and only its
  temporary password works.
- On "Choose a new password", Sara types the temporary password itself: it is refused with
  "Choose a password different from the temporary one." and nothing changes.
- Sara logs out, or her session times out, before choosing a new password: the temporary password
  still works until 24 hours after the reset, and her next login takes her to "Choose a new
  password" again.
- Staff reset Sara's password at 10:00 on 19 Dec: at 09:59 on 20 Dec the temporary password logs
  her in; at 10:00 on 20 Dec it gives "Wrong email or password." and she phones the kitchen again.
- Sara is on "Choose a new password" when the 24 hours run out: saving is refused, her session
  ends, and she is sent to the login page.
- Wrong passwords tried against an account waiting for a new password count towards the lock as
  usual.
- An email that has no account never locks anything; each try just shows "Wrong email or
  password."
- A locked account that is already logged in on another device stays logged in there; the lock
  only stops new logins.
- Wrong logins at `/admin/login` never count towards a customer's lock, and wrong logins at
  `/login` never count towards the staff lock.
- The staff username and password at `/login` are refused with "Wrong email or password."; a
  customer's email and password at `/admin/login` are refused with "Wrong username or password."
- A logged-in customer opens any `/admin` page: refused with the friendly 403 page; no staff
  data is shown.
- Staff (logged in at `/admin/login`) open "My orders" or "My account": refused with the friendly
  403 page; staff have no customer account.
- A logged-in customer opens `/login` or the sign-up page: they are taken to "My account" instead.
- A form sent without the anti-forgery token (sign-up, login, log out, account details): refused
  with the friendly 403 page and nothing changes (SEC-3).
- Logging in starts a new session, so a session id known before login is worthless after it; the
  cart moves to the new session.
- The 30 minutes count from the customer's last request. A customer who places a card order and
  stays on the provider's page longer than 30 minutes is no longer logged in when they come back,
  but the order is still linked to their account and the confirmation page still opens through
  its private link.
- A "My orders" page number that is not a number, is 0 or negative: page 1 is shown. A page
  number after the last page: the last page is shown.
- Two of Sara's orders placed in the same second: the one with the higher order number comes
  first.
- An order's details always show the name, mobile and address stored on that order, not the
  account's current details.
- With JavaScript turned off, sign-up, login, log out, saving account details and paging "My
  orders" all work with normal form posts and links.

## Requirements *(mandatory)*

### Functional Requirements

**Sign-up (F6, SEC-2, SEC-6)**

- **FR-001**: A visitor MUST be able to create an account with name, email, mobile, password and
  an optional default address. Every field is checked on the server.
- **FR-002**: Name MUST follow 002 FR-005 (2-80 characters, same characters and message "Enter
  your name (2 to 80 characters).").
- **FR-003**: Email MUST be trimmed, saved in lower case, unique across accounts, at most 254
  characters, and in a valid format: one `@`, at least one character before it, a domain after it
  that contains a dot, and no spaces. A wrong format, or an empty email, shows "Enter a valid email address." (Clarifications).
- **FR-004**: An email that already has an account MUST show "An account with this email already
  exists. Log in instead." with a link to the login page, and MUST NOT create a second account,
  even when two sign-ups arrive at the same moment.
- **FR-005**: Mobile MUST follow R-2 and 002 FR-006 (same message, saved as `+9715X` + 7 digits).
- **FR-006**: Password MUST be 10 to 64 characters with at least one letter and at least one
  digit; otherwise "Use 10 to 64 characters with at least one letter and one number." The password
  is taken exactly as typed (not trimmed). Every character of it counts when it is checked at
  login.
- **FR-007**: The default address is optional. When given, it MUST follow 002 FR-007 (5-300
  characters, message "Enter your delivery address (5 to 300 characters).").
- **FR-008**: The password MUST be stored only as a bcrypt hash. The plain password MUST NOT be
  stored, shown on any page (including when a form is sent back with errors) or written to any log
  (SEC-2, PRI-3).
- **FR-009**: Sign-up MUST be all or nothing: if any field is wrong, no account is created, every
  error appears under its own field in the danger colour with a red border, the first wrong field
  gets focus, and every value typed stays in the form except the password (UI-10).
- **FR-010**: After a successful sign-up the new customer MUST be logged in and returned to the
  page they came from (the menu if none). Their cart is kept.
- **FR-011**: A new account MUST get only the customer role. No value sent from the browser can
  give an account the ADMIN role or any other role (F6).

**Login, lock and logout (F6, SEC-4)**

- **FR-012**: Customers MUST log in at `/login` with email and password. The email is trimmed and
  matched without regard to letter case. Staff login stays separate at `/admin/login` (F5).
- **FR-013**: A wrong password, an email with no account, or empty fields MUST all show the same
  message "Wrong email or password.", so the page never shows which one was wrong. The email typed
  is kept; the password field is emptied.
- **FR-014**: After 5 wrong passwords in a row for an account, that account MUST be locked for 15
  minutes. The 5th wrong try already shows "Too many attempts. Try again in 15 minutes." During the
  lock every login to that account, even with the right password, MUST show the same message and
  MUST NOT log anyone in. Tries during the lock, right or wrong, are not counted and never make the
  lock longer: it always ends 15 minutes after the 5th wrong password.
- **FR-015**: A correct login MUST reset the account's count of wrong passwords to 0. When the 15
  minutes are over the count starts again at 0. The count and the lock end time are kept with the
  account, so a restart of the site does not clear them (section 7).
- **FR-016**: After logging in, the customer MUST return to the page they asked for (for example
  "My orders"), or to the menu if they opened `/login` directly. Their cart is kept. Logging in
  MUST start a new session.
- **FR-017**: A customer MUST be able to log out from every page. Logging out MUST end the session
  (which also empties the cart) and send them to the menu.
- **FR-018**: A customer session MUST end after 30 minutes without a request from the customer.
- **FR-019**: A logged-in customer MUST be refused with the friendly 403 page on every `/admin`
  page and action, and MUST see no staff data (F5, 003 FR-007). Staff logged in at `/admin/login`
  MUST likewise be refused with 403 on customer account pages.
- **FR-020**: A logged-in customer opening `/login` or the sign-up page MUST be taken to "My
  account".

**Checkout for a logged-in customer (F3, F6)**

- **FR-021**: For a logged-in customer, the checkout form MUST be filled in with the account's
  name, mobile and default address (empty if there is none). The payment method starts on "Cash on
  delivery", exactly as for guests (F3).
- **FR-022**: The customer MAY change any filled-in value for this order. The order uses the values
  sent with the form, checked by the same F3 rules and messages; the account's details MUST NOT
  change because of it.
- **FR-023**: An order placed while logged in MUST be linked to that account at the moment it is
  placed, for cash and card orders alike. An order placed while not logged in MUST NOT be linked
  to any account, then or later (F7).
- **FR-024**: Guest checkout MUST keep working exactly as in F3 and F4; no step requires a visitor
  to sign up or log in.
- **FR-024a**: For visitors who are not logged in, checkout MUST show the line "Have an account?
  Log in" above the form. The link MUST lead to `/login` and, after a successful login, back to
  checkout with the cart kept and the form filled in (FR-021). The line is not shown to logged-in
  customers, and checkout has no "Sign up" link.

**My account (F6)**

- **FR-025**: "My account" MUST show the account's email (not editable) and let the customer change
  name, mobile and default address with the sign-up rules (FR-002, FR-005, FR-007). Email and
  password cannot be changed here.
- **FR-026**: Saving MUST be all or nothing, with the error behaviour of FR-009. On success the new
  details are saved and the page shows the note "Your details are saved." above the form, in a
  place screen readers announce, without moving the page (Clarifications).
- **FR-027**: Changing account details MUST NOT change any order already placed; each order keeps
  the name, mobile and address it was placed with.

**My orders (F7, R-1, R-7)**

- **FR-028**: "My orders" at `/account/orders` MUST require a customer login. A visitor who is not
  logged in MUST be sent to `/login` and, after logging in, back to "My orders".
- **FR-029**: It MUST list only the orders linked to the logged-in customer's account (FR-023), in
  any status, newest first by time placed; orders placed in the same second are ordered by order
  number, highest first.
- **FR-030**: It MUST show 10 orders per page, with the current page number and links to the
  previous and next pages where they exist.
- **FR-031**: Each row MUST show the order number, the date and time placed in Dubai time in the
  format `18 Dec 2026, 13:30 Dubai time`, the number of items (sum of the quantities), the total as
  `65.00 AED`, the status as a plain label (002 FR-019a) and "Paid" or "Not paid". A card order that
  is CANCELLED and not paid MUST read "Payment failed" instead of "Cancelled".
- **FR-032**: With no orders, the page MUST show "You have no orders yet." with a link to the menu.

**Opening one order (F7, SEC-4, R-8)**

- **FR-033**: From "My orders" the customer MUST be able to open each order on a page in their
  account, addressed by its order number (`/account/orders/FB-0012`). It shows the same details as
  the confirmation page (002 FR-019), with the status label of FR-031.
- **FR-034**: The server MUST check, for every such request, that the order is linked to the
  logged-in customer's account. When it is not (another customer's order, a guest order, an order
  number that does not exist, or a value that is not an order number), the answer MUST be the same
  "Order not found." page with status 404, so it never shows whether the order exists.
- **FR-035**: The private link of every order (R-8) MUST keep working as in 002, for guest and
  customer orders alike. Plain database ids MUST NOT open an order anywhere.

**Staff reset of a customer password (F5, F6)**

- **FR-042**: Staff MUST be able to look up a customer account by its email (trimmed, without
  regard to letter case) on a staff page that requires the ADMIN role like every `/admin` page.
  An email with no account MUST show "No customer account has this email." and change nothing.
- **FR-043**: Before resetting, staff MUST be asked "Reset the password for sara@example.com?" (with
  that account's email) with "Yes" and "No". Only "Yes" resets; with JavaScript off the question is
  its own page.
- **FR-044**: A reset MUST create a new random temporary password of 12 characters that follows the
  F6 password rule (FR-006), store only its bcrypt hash, and show it to staff once, right after they
  answer "Yes" (a reload shows the form again, never the password and never a second reset): "Temporary password for sara@example.com: [password]. Read it to the customer
  now. It is shown only once and works for 24 hours." It MUST NOT be stored in plain form, logged, sent anywhere, or shown again.
- **FR-045**: A reset MUST make the old password stop working at once, clear the count of wrong
  passwords and any lock, and end every session that account has open.
- **FR-046**: A reset MUST NOT change the account's name, email, mobile, default address or orders.
- **FR-047**: A reset MAY be logged with the account's internal number and the time, never the
  email or any password (PRI-3).
- **FR-048**: The reset page and its form MUST carry the anti-forgery token (SEC-3) and follow
  UI-1 to UI-12 like the other staff pages (003 FR-032).

**Choosing a new password after a staff reset (F6)**

- **FR-049**: A staff reset MUST mark the account as needing a new password. After logging in with
  the temporary password, the customer MUST be taken to "Choose a new password"; every other page
  and action, except logging out, MUST send them back there until they have saved one.
- **FR-050**: The new password MUST follow FR-006 (same message) and MUST NOT be the temporary
  password; that is refused with "Choose a password different from the temporary one." Both checks
  run on the server, and the form carries the anti-forgery token.
- **FR-051**: Saving a valid new password MUST store only its bcrypt hash, make the temporary
  password stop working, clear the mark, and take the customer on to the page they asked for (the
  menu if none) with their cart kept.
- **FR-052**: Until a new password is saved, and for at most 24 hours after the reset, the
  temporary password keeps working and every login with it leads back to "Choose a new password".
  From 24 hours after the reset, logging in with it MUST show "Wrong email or password." and count
  as a wrong password; the account then has no working password until staff reset it again. The
  lock rules (FR-014, FR-015) apply as usual.

**Security, privacy and look and feel**

- **FR-036**: Every customer form (sign-up, login, log out, account details) MUST carry the
  anti-forgery token; a form without it is refused (SEC-3).
- **FR-037**: Logs MUST NOT contain passwords, full addresses or card data (PRI-3). Logins, locks
  and detail changes MAY be logged with the account's internal number only, never the email typed.
- **FR-038**: Account pages and error pages MUST NOT show technical details (SEC-7). Names,
  addresses and other text typed by customers MUST be shown as plain text, never as page markup.
- **FR-039**: Only the data PRI-1 allows is stored for an account: name, email, mobile, default
  address, password hash, the wrong-password count, the lock end time, whether a new password must be
  chosen and when the temporary password expires (FR-049, FR-052), and the time the account was created (section 7).
- **FR-040**: The sign-up, login, "My account", "My orders" and order pages MUST follow UI-1 to
  UI-12 with the same design tokens: labels above inputs, inputs at least 48 px tall, errors under
  their field, visible keyboard focus, no sideways scrolling at 375 px, tap targets at least 44 px.
  The header shows "Log in" and "Sign up" to visitors, and "My orders", "My account" and "Log out"
  to logged-in customers, at both widths. Screenshots at 375 px and 1280 px are saved in
  `docs/screenshots/`.
- **FR-041**: Every message on these pages MUST be the exact wording from F3, F6 and F7: "An
  account with this email already exists. Log in instead.", "Use 10 to 64 characters with at
  least one letter and one number.", "Wrong email or password.", "Too many attempts. Try again in
  15 minutes.", "Order not found.", "You have no orders yet." and the F3 field messages; plus the
  agreed messages "Enter a valid email address." (FR-003), "Your details are saved." (FR-026),
  "Have an account? Log in" (FR-024a), "Reset the password for sara@example.com?" (FR-043), "No
  customer account has this email." (FR-042), the temporary-password text (FR-044), the page title
  "Choose a new password" (FR-049) and "Choose a password different from the temporary one."
  (FR-050).

### Key Entities *(include if feature involves data)*

- **Customer account**: one per email. Name, email (unique, lower case), mobile (`+9715X…`),
  default address (optional), password hash, count of wrong passwords in a row, lock end time
  (empty when not locked), whether a new password must be chosen after a staff reset and when
  that temporary password expires, time created. Has the customer role only.
- **Order (from 002)**: gains its optional link to the customer account that placed it while
  logged in; guest orders have no link. Its own name, mobile and address are never changed by
  account edits.
- **Order line (from 002)**: read only; its copied name, price and quantity give the "number of
  items" and line totals in "My orders".

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A visitor on a 375 px phone can sign up in under 2 minutes, and a returning customer
  with a full cart reaches a filled-in checkout with one tap after logging in, typing nothing.
- **SC-002**: 100% of tries to open another customer's order, a guest order or a made-up order
  number from a customer account give the same "Order not found." page with status 404, with no
  difference in wording.
- **SC-003**: A wrong password and an unknown email give exactly the same page and message in 100%
  of tries.
- **SC-004**: After 5 wrong passwords in a row, 0 logins to that account succeed for the next 15
  minutes, even with the right password; after the 15 minutes the right password works on the
  first try.
- **SC-005**: 0 guest orders ever appear in any customer's "My orders".
- **SC-006**: Every wrong value listed in F3, F6 and the edge cases is refused with its exact
  message, and every boundary value (name 2 and 80 characters, address 5 and 300, password 10 and
  64) is accepted.
- **SC-007**: No password appears in any stored record, page or log in plain form, in 100% of
  checks; every stored password is a bcrypt hash.
- **SC-008**: 100% of `/admin` addresses opened as a logged-in customer are refused with 403 and
  show no staff data.
- **SC-009**: A session left unused for 30 minutes is logged out in 100% of tries.
- **SC-010**: Every time shown in "My orders" and on an order page matches Dubai time (UTC+4).
- **SC-011**: Changing account details alters 0 past orders.
- **SC-012**: After a staff reset, the old password logs in 0 times and the account's open sessions
  are ended in 100% of tries; the temporary password appears in 0 logs or stored records.
- **SC-013**: After a staff reset, 100% of logins with the temporary password within 24 hours lead
  to "Choose a new password", 0 other pages open until a new password is saved, and 0 logins with
  it succeed from 24 hours after the reset.

## Assumptions

- **Scope** (F6, F7 "Not included" and section 3.2): no password reset by email, no login with
  Google or Apple, no "Order again", no PDF invoices, no cancelling from the customer side, no
  deleting the account from the website (staff do it on request), no saving the cart to the account
  between devices (F2). F6 lets customers change only name, mobile and default address, so
  changing the email or the password from the website is not built either. A customer who forgets
  their password phones the kitchen and staff reset it on the staff page of User Story 7
  (Clarifications; section 3.2 says staff reset passwords by hand).
- The customer status labels and the "Order not found." page are the ones agreed in 002 (FR-019a
  and the existing not-found page); "Payment failed" is the F7 label for unpaid cancelled card
  orders.
- "Number of items" means the sum of the quantities, the same count the header cart badge uses.
- The order page in the account uses the readable order number in its address. This is safe because
  every request is checked against the logged-in account (FR-034); the guest rule R-8 ("plain
  numbers never open an order") still holds for the private link and for database ids.
- Signing up already shows whether an email has an account (F6 requires the "already exists"
  message), so the login lock, which can also reveal that, adds no new exposure. Locks apply only to
  emails that have an account.
- Anyone who knows a customer's email can lock that account for up to 15 minutes by guessing; F6
  accepts this. Sessions already logged in are not affected.
- The cart lives in the session (F2), so it survives logging in and is emptied by logging out or by
  the 30-minute timeout; on a shared device this keeps the next person from seeing it.
- Customers may log in on several devices at once.
- "The page they came from" (FR-010, FR-016, User Story 1) means the menu, the cart or checkout,
  or an account page that sent them to log in. From any other page (for example an order's private
  link) they go to the menu, because a private order link must never be put into another address
  (R-8).
- The 403 rule for customers on `/admin` pages was designed in 003 and its test was left for when
  accounts exist; that test is part of this feature.
- The two agreed messages ("Enter a valid email address." and "Your details are saved.") were
  added to docs/REQUIREMENTS.md F6 on 2026-12-19, so the requirements and this spec agree.
- The staff reset page, the "Choose a new password" step with its 24-hour expiry, the lock timing
  and the checkout line "Have an account? Log in", with all their wording, were added to
  docs/REQUIREMENTS.md (sections 2, 3.2, F3, F6 and 7) on 2026-12-19, so the requirements and this
  spec agree. The staff reset page is a staff page and touches the F5 staff area; it is built as its
  own change after F6 and F7.
- Sample accounts in `data.sql` (if any) are fake, for local runs only, and their passwords are
  stored as hashes, never in plain text (SEC-1).
