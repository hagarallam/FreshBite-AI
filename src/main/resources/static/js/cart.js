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
    var ADDED_MS = 1500;
    var QUANTITY_DELAY_MS = 350;
    var FALLBACK_ERROR = 'Something went wrong. Please try again.';

    // ---------- talking to the server ----------

    function send(form) {
        return fetch(form.action, {
            method: 'POST',
            body: new FormData(form),            // includes dishId and the hidden _csrf token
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

    // ---------- menu: Add ----------

    // Timers that turn "Added ✓" back into "Add", one per button.
    var addedTimers = new WeakMap();

    function handleAdd(form) {
        var button = form.querySelector('button');
        var label = button.querySelector('.btn__label');
        var card = form.closest('[data-dish]');
        if (button.getAttribute('aria-disabled') === 'true') {
            return;                               // already waiting: never add twice
        }
        // aria-disabled (not the disabled property) keeps keyboard focus on the button while
        // waiting; the check above is what stops a second press.
        clearTimeout(addedTimers.get(button));
        button.setAttribute('aria-disabled', 'true');
        button.classList.remove('is-added');
        button.classList.add('is-busy');
        label.textContent = 'Adding…';

        send(form).then(function (answer) {
            button.classList.remove('is-busy');
            if (answer.ok) {
                clearInlineAlert(card);
                label.textContent = 'Added ✓';
                button.classList.add('is-added');
                button.removeAttribute('aria-disabled');   // a quick second tap adds one more
                updateHeader(answer.summary);
                toast(answer.confirmation, false, true);
                addedTimers.set(button, setTimeout(function () {
                    label.textContent = 'Add';
                    button.classList.remove('is-added');
                }, ADDED_MS));
            } else {
                label.textContent = 'Add';
                button.removeAttribute('aria-disabled');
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
        }
    });

    document.addEventListener('click', function (event) {
        var step = event.target.closest('[data-step]');
        if (!step) {
            return;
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
})();
