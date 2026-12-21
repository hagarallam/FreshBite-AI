/*
 * FreshBite cart interactions (UI-7, UI-8). Plain JavaScript, no framework, no build step.
 *
 * Progressive enhancement: every cart form works without this file (it posts and redirects).
 * With it, the same form is sent in the background (fetch + the form's own CSRF token) and the
 * page updates in place: no reload, and the page never scrolls by itself (UI-9).
 * The server checks every rule and sends back all numbers and messages; nothing is calculated here.
 */
(function () {
    'use strict';

    var TOAST_MS = 3000;
    var QUANTITY_DELAY_MS = 350;
    var FALLBACK_ERROR = 'Something went wrong. Please try again.';
    // Where the dish card's + and − send the whole new quantity (007, research R2).
    var CART_URLS = { add: '/cart/add', update: '/cart/update', remove: '/cart/remove' };

    // ---------- talking to the server ----------

    function send(form) {
        return post(form.action, new FormData(form));   // includes dishId and the hidden _csrf token
    }

    // An answer that is not JSON (for example the 403 page when the session has run out and the
    // anti-forgery token is refused) counts as a failed request.
    function post(url, body) {
        return fetch(url, {
            method: 'POST',
            body: body,
            headers: { 'X-Requested-With': 'fetch', 'Accept': 'application/json' },
            credentials: 'same-origin'
        }).then(function (response) {
            var type = response.headers.get('Content-Type') || '';
            if (type.indexOf('application/json') === -1) {
                throw new Error('Unexpected answer ' + response.status);
            }
            return response.json().then(function (answer) {
                if (answer && answer.redirect) {
                    // The server says where to go first, e.g. "Choose a new password" (409, R5).
                    window.location.assign(answer.redirect);
                    return new Promise(function () {});   // nothing is redrawn: the page is leaving
                }
                return answer;
            });
        });
    }

    // ---------- header summary (UI-4) ----------

    function updateHeader(summary) {
        var button = document.querySelector('[data-cart-button]');
        if (!button || !summary) {
            return;
        }
        button.querySelector('[data-cart-count]').textContent = summary.itemCount;
        button.querySelector('[data-cart-total]').textContent = summary.totalText;
        button.setAttribute('aria-label', summary.label);
        button.classList.remove('is-bumped');
        void button.offsetWidth;                 // restart the pulse animation
        button.classList.add('is-bumped');
    }

    // ---------- toast (UI-7) ----------

    function toast(text, isError, withCartLink) {
        var region = document.querySelector('[data-toast-region]');
        if (!region || !text) {
            return;
        }
        region.textContent = '';
        var box = document.createElement('div');
        box.className = isError ? 'toast toast--error' : 'toast';
        box.setAttribute('role', isError ? 'alert' : 'status');
        var message = document.createElement('span');
        message.textContent = text;
        box.appendChild(message);
        if (withCartLink) {
            var link = document.createElement('a');
            link.href = '/cart';
            link.textContent = 'View cart';
            box.appendChild(link);
        }
        region.appendChild(box);
        setTimeout(function () {
            box.classList.add('is-leaving');
            setTimeout(function () { box.remove(); }, 260);
        }, TOAST_MS);
    }

    // An inline message in the danger colour (role="alert"), placed just *after* the control the
    // visitor used, so that control never moves under their finger (UI-9).
    function showInlineAlert(container, after, text) {
        clearInlineAlert(container);
        var alert = document.createElement('p');
        alert.className = 'alert';
        alert.setAttribute('role', 'alert');
        alert.setAttribute('data-js-alert', '');
        alert.textContent = text;
        after.parentNode.insertBefore(alert, after.nextSibling);
        return alert;
    }

    function clearInlineAlert(container) {
        var old = container.querySelectorAll('[data-js-alert], [role="alert"]');
        for (var i = 0; i < old.length; i++) {
            old[i].remove();
        }
        var wrong = container.querySelectorAll('[aria-invalid="true"]');
        for (var j = 0; j < wrong.length; j++) {
            wrong[j].removeAttribute('aria-invalid');
            wrong[j].removeAttribute('aria-describedby');
        }
    }

    // A refused quantity (UI-10): message under the box, red border, focus on the box.
    function showFieldError(lineElement, input, text) {
        var alert = showInlineAlert(lineElement, input.closest('.stepper'), text);
        alert.id = 'quantity-error-' + lineElement.getAttribute('data-dish-id');
        input.setAttribute('aria-invalid', 'true');
        input.setAttribute('aria-describedby', alert.id);
        input.focus({ preventScroll: true });   // the page never scrolls by itself (UI-9)
    }

    // A cart line shows that it is being saved, and ignores taps until the server answers.
    function setBusy(lineElement, busy) {
        if (busy) {
            lineElement.setAttribute('aria-busy', 'true');
        } else {
            lineElement.removeAttribute('aria-busy');
        }
    }

    // ---------- menu: the dish card's quantity control (007) ----------

    // Draws "− [n] +" from the server's numbers. + is greyed (aria-disabled, so it keeps focus)
    // at the most this dish may have: the stock left or 20 (FR-006).
    function renderCardStepper(stepper, quantity, max) {
        stepper.setAttribute('data-quantity', String(quantity));
        stepper.setAttribute('data-max', String(max));
        stepper.querySelector('[data-card-number]').textContent = quantity;
        var plus = stepper.querySelector('[data-step="1"] button');
        plus.disabled = false;
        if (quantity >= max) {
            plus.setAttribute('aria-disabled', 'true');
        } else {
            plus.removeAttribute('aria-disabled');
        }
    }

    // After a successful Add the card swaps "+ Add" for "− 1 +"; focus moves to the new + because
    // the pressed button is gone (FR-010), and the page does not move (UI-9).
    function showCardStepper(card, form, line) {
        var stepper = card.querySelector('[data-card-stepper]');
        if (!stepper || !line) {
            return;
        }
        var state = cardState(stepper);
        state.confirmed = line.quantity;
        state.max = line.maxQuantity;
        state.queue = [];
        renderCardStepper(stepper, line.quantity, line.maxQuantity);
        form.hidden = true;
        stepper.hidden = false;
        stepper.querySelector('[data-step="1"] button').focus({ preventScroll: true });
    }

    // ---------- menu: + and − on the dish card (007, research R2) ----------

    // One state per card: confirmed (the quantity in the last server answer, or as drawn), max,
    // queue (taps not yet sent, +1 or −1, in order) and sending (the tap on its way, 0 when none).
    var cardStates = new WeakMap();

    function cardState(stepper) {
        var state = cardStates.get(stepper);
        if (!state) {
            state = {
                confirmed: parseInt(stepper.getAttribute('data-quantity'), 10) || 0,
                max: parseInt(stepper.getAttribute('data-max'), 10) || 0,
                queue: [],
                sending: 0
            };
            cardStates.set(stepper, state);
        }
        return state;
    }

    // What the card shows: the confirmed quantity plus every tap not yet answered.
    function shownQuantity(state) {
        var shown = state.confirmed + state.sending;
        for (var i = 0; i < state.queue.length; i++) {
            shown += state.queue[i];
        }
        return shown;
    }

    // Shows "+ Add" at 0, otherwise "− [n] +". When the button that had focus is hidden by the
    // swap, focus goes to the control that took its place (FR-010), and the page does not move.
    function drawCard(stepper, quantity, max) {
        var card = stepper.closest('[data-dish]');
        var addForm = card.querySelector('[data-cart-form="add"]');
        var hadFocus = card.contains(document.activeElement);
        if (quantity > 0) {
            renderCardStepper(stepper, quantity, max);
        }
        stepper.hidden = quantity <= 0;
        addForm.hidden = quantity > 0;
        var active = document.activeElement;
        if (hadFocus && (!card.contains(active) || active.closest('[hidden]'))) {
            var next = quantity > 0 ? stepper.querySelector('[data-step="1"] button') : addForm.querySelector('button');
            next.focus({ preventScroll: true });
        }
    }

    function handleCardStep(form) {
        var stepper = form.closest('[data-card-stepper]');
        var state = cardState(stepper);
        var step = parseInt(form.getAttribute('data-step'), 10);
        var shown = shownQuantity(state);
        if (step > 0 && shown >= state.max) {
            return;                               // greyed +: the stock left or 20 is reached (FR-006)
        }
        if (step < 0 && shown <= 0) {
            return;
        }
        state.queue.push(step);
        clearInlineAlert(stepper.closest('[data-dish]'));
        drawCard(stepper, shownQuantity(state), state.max);
        sendNextStep(stepper);
    }

    // Screen readers hear the new number once per saved change, e.g. "Koshari in cart: 3" (UI-6).
    function announce(stepper, quantity) {
        var region = document.querySelector('[data-cart-announce]');
        if (!region) {
            return;
        }
        region.textContent = stepper.getAttribute('data-dish-name') + ' in cart: ' + quantity;
    }

    // Sends the oldest waiting tap, once the one before it has been answered. The request carries
    // the whole new quantity, so a repeated request can never count twice.
    function sendNextStep(stepper) {
        var state = cardState(stepper);
        if (state.sending !== 0 || state.queue.length === 0) {
            return;
        }
        var step = state.queue.shift();
        var target = state.confirmed + step;
        var card = stepper.closest('[data-dish]');
        var body = new FormData(stepper.querySelector('form'));   // dishId and the _csrf token
        body.delete('quantity');
        var url;
        if (state.confirmed === 0) {
            url = CART_URLS.add;                  // update only changes a dish already in the cart
        } else if (target <= 0) {
            url = CART_URLS.remove;
        } else {
            url = CART_URLS.update;
            body.set('quantity', String(target));
        }
        state.sending = step;

        post(url, body).then(function (answer) {
            state.sending = 0;
            state.confirmed = answer.line ? answer.line.quantity : 0;
            if (answer.line) {
                state.max = answer.line.maxQuantity;
            }
            if (answer.ok) {
                updateHeader(answer.summary);
                announce(stepper, state.confirmed);
                drawCard(stepper, shownQuantity(state), state.max);
                sendNextStep(stepper);
            } else {
                state.queue = [];                 // the waiting taps are dropped (FR-014)
                drawCard(stepper, state.confirmed, state.max);
                showInlineAlert(card, stepper.closest('.dish-card__footer'), answer.message);
            }
        }).catch(function () {
            state.sending = 0;
            state.queue = [];
            drawCard(stepper, state.confirmed, state.max);
            toast(FALLBACK_ERROR, true, false);
        });
    }

    // The server draws + as disabled at the limit; with the script it becomes aria-disabled
    // instead, so it can keep keyboard focus.
    function initCardSteppers() {
        var steppers = document.querySelectorAll('[data-card-stepper]');
        for (var i = 0; i < steppers.length; i++) {
            var state = cardState(steppers[i]);
            if (state.confirmed > 0) {
                renderCardStepper(steppers[i], state.confirmed, state.max);
            }
        }
    }

    // ---------- menu: Add ----------

    function handleAdd(form) {
        var button = form.querySelector('button');
        var label = button.querySelector('.btn__label');
        var card = form.closest('[data-dish]');
        if (button.getAttribute('aria-disabled') === 'true') {
            return;                               // already waiting: never add twice
        }
        var stepper = card.querySelector('[data-card-stepper]');
        var state = stepper ? cardState(stepper) : null;
        if (state && (state.sending !== 0 || state.queue.length > 0)) {
            // "+ Add" came back after − while that change is still on its way: wait in the same
            // queue, so the server gets the remove first and then the add.
            state.queue.push(1);
            drawCard(stepper, shownQuantity(state), Math.max(state.max, 1));
            sendNextStep(stepper);
            return;
        }
        // aria-disabled (not the disabled property) keeps keyboard focus on the button while
        // waiting; the check above is what stops a second press.
        button.setAttribute('aria-disabled', 'true');
        button.classList.add('is-busy');
        label.textContent = 'Adding…';

        send(form).then(function (answer) {
            button.classList.remove('is-busy');
            label.textContent = 'Add';
            button.removeAttribute('aria-disabled');   // ready again if the card goes back to "+ Add"
            if (answer.ok) {
                clearInlineAlert(card);
                showCardStepper(card, form, answer.line);
                updateHeader(answer.summary);
                toast(answer.confirmation, false, true);
            } else {
                showInlineAlert(card, form.closest('.dish-card__footer'), answer.message);  // under the button
                toast(answer.message, true, false);
            }
        }).catch(function () {
            button.classList.remove('is-busy');
            label.textContent = 'Add';
            button.removeAttribute('aria-disabled');
            toast(FALLBACK_ERROR, true, false);
        });
    }

    // ---------- cart page: quantity and remove (UI-8) ----------

    function updateCartSummary(answer) {
        var items = document.querySelector('[data-summary-items]');
        var total = document.querySelector('[data-summary-total] strong');
        if (items) {
            items.textContent = answer.summary.itemsText;
        }
        if (total) {
            total.textContent = answer.summary.totalText;
        }
        var checkout = document.querySelector('[data-checkout-link]');
        if (checkout) {
            checkout.hidden = answer.summary.itemCount === 0;   // only when a line can be ordered (FR-001)
        }
        updateHeader(answer.summary);
    }

    function renderLine(lineElement, line) {
        var input = lineElement.querySelector('[data-quantity]');
        var total = lineElement.querySelector('[data-line-total]');
        var status = lineElement.querySelector('[data-line-status]');
        input.value = line.quantity;
        input.defaultValue = String(line.quantity);
        total.textContent = line.counted && line.lineTotalText ? line.lineTotalText : '';
        lineElement.classList.toggle('is-marked', !line.counted);
        if (line.message) {
            if (!status) {
                status = document.createElement('p');
                status.className = 'alert line-status';
                status.setAttribute('data-line-status', '');
                lineElement.querySelector('.cart-line__info').appendChild(status);
            }
            status.textContent = line.message;
        } else if (status) {
            status.remove();
        }
    }

    function handleUpdate(form) {
        var lineElement = form.closest('[data-cart-line]');
        var input = form.querySelector('[data-quantity]');
        if (input.value === input.defaultValue) {
            return;                               // nothing changed
        }
        setBusy(lineElement, true);
        send(form).then(function (answer) {
            setBusy(lineElement, false);
            if (answer.line) {
                renderLine(lineElement, answer.line);
            }
            if (answer.ok) {
                clearInlineAlert(lineElement);
                updateCartSummary(answer);
            } else {
                input.value = input.defaultValue; // the cart is unchanged: show what it really holds
                showFieldError(lineElement, input, answer.message);
                toast(answer.message, true, false);
            }
        }).catch(function () {
            setBusy(lineElement, false);
            input.value = input.defaultValue;
            toast(FALLBACK_ERROR, true, false);
        });
    }

    function handleRemove(form) {
        var lineElement = form.closest('[data-cart-line]');
        if (lineElement.getAttribute('aria-busy') === 'true') {
            return;                               // already being saved
        }
        setBusy(lineElement, true);
        send(form).then(function (answer) {
            updateCartSummary(answer);
            lineElement.classList.add('is-removing');
            setTimeout(function () {
                lineElement.remove();
                if (answer.empty) {
                    showEmptyCart();
                }
            }, 200);
        }).catch(function () {
            setBusy(lineElement, false);
            toast(FALLBACK_ERROR, true, false);
        });
    }

    function showEmptyCart() {
        var layout = document.querySelector('[data-cart-layout]');
        var template = document.getElementById('empty-cart-template');
        if (layout && template) {
            layout.replaceWith(template.content.cloneNode(true));
        }
    }

    // Stepper buttons change the box, then the change is sent after a short pause, so several
    // quick taps become one request.
    var timers = new WeakMap();

    function scheduleUpdate(form) {
        clearTimeout(timers.get(form));
        timers.set(form, setTimeout(function () { handleUpdate(form); }, QUANTITY_DELAY_MS));
    }

    // ---------- wiring ----------

    document.addEventListener('submit', function (event) {
        var form = event.target;
        var kind = form.getAttribute('data-cart-form');
        if (!kind || !window.fetch || !window.FormData) {
            return;                               // plain form post (works without JavaScript)
        }
        event.preventDefault();
        if (kind === 'add') {
            handleAdd(form);
        } else if (kind === 'update') {
            clearTimeout(timers.get(form));
            handleUpdate(form);
        } else if (kind === 'remove') {
            handleRemove(form);
        } else if (kind === 'card-step') {
            handleCardStep(form);
        }
    });

    document.addEventListener('click', function (event) {
        var step = event.target.closest('[data-step]');
        if (!step || step.closest('[data-card-stepper]')) {
            return;                               // the dish card's buttons are forms of their own
        }
        var form = step.closest('form');
        var input = form.querySelector('[data-quantity]');
        var current = parseInt(input.value, 10);
        if (isNaN(current)) {
            current = parseInt(input.defaultValue, 10) || 1;
        }
        // The box stays within 1-20; the server still checks the rule and the stock left.
        input.value = Math.min(20, Math.max(1, current + parseInt(step.getAttribute('data-step'), 10)));
        scheduleUpdate(form);
    });

    document.addEventListener('change', function (event) {
        if (event.target.matches && event.target.matches('[data-quantity]')) {
            scheduleUpdate(event.target.form);
        }
    });

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initCardSteppers);
    } else {
        initCardSteppers();
    }
})();
