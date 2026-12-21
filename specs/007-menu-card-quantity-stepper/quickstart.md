# Quickstart: Check the Quantity Buttons on the Dish Card

**Feature**: [spec.md](spec.md) | **Contract**: [contracts/ui-routes.md](contracts/ui-routes.md)

## 0. Build and run

In cmd:

```
mvnw verify
mvnw spring-boot:run
```

Open http://localhost:8080. If port 8080 is taken, run
`mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081` and use 8081.

- The sample menu has Koshari (65.00 AED, plenty of stock) and Hawawshi (sold out).
- To test the stock limit, log in as staff (`/admin`; the password is printed once in the
  console) and set a dish's stock to 3.

`mvnw verify` must end with 0 failures and 0 errors. Write down the real summary line.

## 1. Add turns into `− 1 +` (User Story 1)

1. Use an empty cart. Scroll halfway down and press "+ Add" on Koshari.
   - The page does not move.
   - Koshari's card shows `− 1 +`, and no "Added ✓" appears.
   - The header shows `1 item · 65.00 AED` with a short pulse.
   - The toast "Koshari added to your cart." is shown for 3 seconds.
2. Reload the page, then search "kosh", then tap the chip "Mains". Koshari still shows `− 1 +`;
   every other card shows "+ Add".
3. Hawawshi (sold out) shows "Sold out", with no Add and no buttons.

## 2. Change the quantity on the card (User Story 2)

1. Press `+` twice. The card shows 3, the header shows `3 items · 195.00 AED`, there is no toast,
   and the page does not move.
2. Press `−` once. The card shows 2. Open the cart page: Koshari 2, total `130.00 AED`.
3. Go back to the menu and press `−` twice. The card goes back to "+ Add", and the header shows the
   empty cart.
4. **Quick taps**: from "+ Add", tap Add and then `+` four times as fast as you can. The card ends
   at 5 and the header at `5 items · 325.00 AED`. Reload: still 5.
5. **Limit of 20**: take a dish to 20. `+` is greyed out and pressing it does nothing.
6. **Stock limit**: with staff, set a dish's stock to 3, then reload the menu. Add it and press `+`
   twice. At 3, `+` is greyed out.
7. **Stock drops after loading**:
   - Load the menu with the dish at stock 10 and add it.
   - In another browser, staff set its stock to 1.
   - Back on the menu, press `+`. The card shows "Sorry, only 1 left." in red, the number goes
     back to 1, and `+` is greyed out.

## 3. Without JavaScript, keyboard and screen reader (User Story 3)

1. Turn JavaScript off (DevTools → Settings → Debugger → Disable JavaScript). Search "kosh", then
   press Add, `+` and `−` on Koshari. Each press reloads the menu with `?q=kosh` still in the
   address and the card showing the new number. There is no `#` in the address.
2. Still with JavaScript off, take a dish to its stock limit. `+` is greyed out. If the page is old
   and the stock dropped, the message shows under that card.
3. Turn JavaScript back on. Using only the keyboard, Tab to a card's "+ Add" and press Enter. Focus
   lands on the new `+`; Tab order is `−`, then `+`, and both have a visible focus outline.
4. With a screen reader (NVDA or Narrator), move to the Koshari controls. You should hear
   "Decrease quantity of Koshari", "Koshari in cart: 2" and "Increase quantity of Koshari". After
   pressing `+`, it says "Koshari in cart: 3" once.
5. Turn on "reduce motion" in the system settings. Add still swaps to `− 1 +` with no animation.

## 4. Layout

At 375 px and 1280 px wide:
- the `− [n] +` control sits in the card's bottom row next to the price;
- the buttons are round and at least 44 px;
- nothing scrolls sideways.

Save the screenshots `menu-card-stepper` (375 and 1280 px) in `docs/screenshots/`.

## 5. Results (fill in by hand)

| Check | Date | Result |
|---|---|---|
| `mvnw verify` summary line | 2026-12-21 | `Tests run: 1315, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS (baseline 1263; 52 new tests) |
| Section 2 step 4 (quick taps end at 5) | 2026-12-21 | Pass in headless Chrome at 375 and 1280 px: card 5, header `5 items · 325.00 AED`, still 5 after reload |
| Screen reader (section 3 step 4) | | Not done yet (no screen reader here). Names and announcement text are checked by tests |
| Lighthouse Accessibility on the menu ≥ 90 (SC-006) | | Not measured yet |
