/*
 * FreshBite checkout (F3, UI-7, UI-10). Plain JavaScript, no framework, no build step.
 *
 * Progressive enhancement: the checkout form works without this file (it posts, and the server
 * answers 303 to the order or the page again with the errors). With it, the same form is sent in
 * the background (fetch + the form's own CSRF token) and the answer is JSON
 * (contracts/ui-routes.md "Background request"). The server checks every rule and sends every
 * message; nothing is checked or calculated here. The page never scrolls by itself (UI-9).
 * A 401 answer means the browser is no longer logged in: it goes to the login page, which comes
 * back to checkout (US4).
 */
(function () {
    'use strict';

    var TOAST_MS = 3000;
    var BUSY_LABEL = 'Placing order…';
    var FALLBACK_ERROR = 'Something went wrong. Please try again.';
    var FIELDS = ['address'];                    // name and mobile come from the account (US5)

    var form = document.querySelector('[data-checkout-form]');
    if (!form || !window.fetch || !window.FormData) {
        return;                                   // plain form post (works without JavaScript)
    }
    var button = form.querySelector('[data-place-order]');
    var label = button.querySelector('.btn__label');
    var idleLabel = label.textContent;
    var busy = false;

    // ---------- toast (the 001 pattern, UI-7) ----------

    function toast(text) {
        var region = document.querySelector('[data-toast-region]');
        if (!region) {
            return;
        }
        region.textContent = '';
        var box = document.createElement('div');
        box.className = 'toast toast--error';
        box.setAttribute('role', 'alert');
        var message = document.createElement('span');
        message.textContent = text;
        box.appendChild(message);
        region.appendChild(box);
        setTimeout(function () {
            box.classList.add('is-leaving');
            setTimeout(function () { box.remove(); }, 260);
        }, TOAST_MS);
    }

    // ---------- busy button (UI-7) ----------

    function setBusy(on) {
        busy = on;
        button.classList.toggle('is-busy', on);
        if (on) {
            button.setAttribute('aria-busy', 'true');
            button.setAttribute('aria-disabled', 'true');
            label.textContent = BUSY_LABEL;
        } else {
            button.removeAttribute('aria-busy');
            button.removeAttribute('aria-disabled');
            label.textContent = idleLabel;
        }
    }

    // ---------- errors, rendered like the server's markup ----------

    function clearErrors() {
        FIELDS.forEach(function (name) {
            var field = form.querySelector('[data-field="' + name + '"]');
            if (!field) {
                return;
            }
            var input = field.querySelector('#' + name);
            var error = field.querySelector('#' + name + '-error');
            if (error) {
                error.remove();
            }
            field.classList.remove('field--invalid');
            input.removeAttribute('aria-invalid');
            var hint = field.querySelector('.field__hint');
            if (hint && hint.id) {
                input.setAttribute('aria-describedby', hint.id);
            } else {
                input.removeAttribute('aria-describedby');
            }
        });
        form.querySelector('[data-form-alert]').textContent = '';
    }

    function showFieldError(name, text) {
        var field = form.querySelector('[data-field="' + name + '"]');
        if (!field) {
            return null;
        }
        var input = field.querySelector('#' + name);
        var error = document.createElement('p');
        error.id = name + '-error';
        error.className = 'field__error';
        error.setAttribute('role', 'alert');
        error.textContent = text;
        field.appendChild(error);
        field.classList.add('field--invalid');
        input.setAttribute('aria-invalid', 'true');
        var hint = field.querySelector('.field__hint');
        input.setAttribute('aria-describedby', (hint && hint.id ? hint.id + ' ' : '') + error.id);
        return input;
    }

    function markLine(dishId, text) {
        var line = document.getElementById('checkout-line-' + dishId);
        if (!line) {
            return;
        }
        line.classList.add('is-marked');
        line.querySelector('.order-line__total').textContent = '';
        var status = line.querySelector('[data-line-status]');
        if (!status) {
            status = document.createElement('p');
            status.className = 'alert line-status';
            status.setAttribute('data-line-status', '');
            line.appendChild(status);
        }
        status.textContent = text;
    }

    function showFormMessage(text) {
        var box = form.querySelector('[data-form-alert]');
        var alert = document.createElement('p');
        alert.className = 'alert';
        alert.setAttribute('role', 'alert');
        alert.textContent = text;
        box.appendChild(alert);
    }

    // The total and the header without the refused lines: the same numbers as a reloaded page (UI-4).
    function updateTotals(cart) {
        if (!cart) {
            return;
        }
        var total = document.querySelector('[data-checkout-total] strong');
        if (total) {
            total.textContent = cart.totalText;
        }
        var header = document.querySelector('[data-cart-button]');
        if (header) {
            header.querySelector('[data-cart-count]').textContent = cart.itemCount;
            header.querySelector('[data-cart-total]').textContent = cart.totalText;
            header.setAttribute('aria-label', cart.label);
        }
    }

    function render(answer) {
        clearErrors();
        updateTotals(answer.cart);
        var first = null;
        var fieldErrors = answer.fieldErrors || {};
        FIELDS.forEach(function (name) {
            if (fieldErrors[name]) {
                var input = showFieldError(name, fieldErrors[name]);
                first = first || input;
            }
        });
        (answer.lineErrors || []).forEach(function (line) {
            markLine(line.dishId, line.message);
        });
        if (!first && answer.message) {
            showFormMessage(answer.message);      // a line or form problem: say it above the fields
        }
        if (first) {
            first.focus();                        // the first wrong field, as the plain page's autofocus does
        }
    }

    // ---------- sending ----------

    form.addEventListener('submit', function (event) {
        event.preventDefault();
        if (busy) {
            return;                               // a second press while waiting does nothing
        }
        setBusy(true);
        fetch(form.action, {
            method: 'POST',
            body: new FormData(form),             // the typed values, the token and the hidden _csrf
            headers: { 'X-Requested-With': 'fetch', 'Accept': 'application/json' },
            credentials: 'same-origin'
        }).then(function (response) {
            if (response.status === 401) {
                // Not logged in (any more): an order needs an account; log in and come back (US4).
                window.location.assign('/login?from=/checkout');
                return;
            }
            var type = response.headers.get('Content-Type') || '';
            if (type.indexOf('application/json') === -1) {
                setBusy(false);
                form.submit();                    // not our JSON: let the plain form path handle it
                return;
            }
            return response.json().then(function (answer) {
                if (answer.redirect) {
                    window.location.assign(answer.redirect);   // the order, or the page loaded again
                    return;
                }
                if (answer.cartEmpty) {
                    window.location.assign(form.action);
                    return;
                }
                setBusy(false);
                render(answer);
            });
        }).catch(function () {
            setBusy(false);
            toast(FALLBACK_ERROR);
        });
    });
}());
