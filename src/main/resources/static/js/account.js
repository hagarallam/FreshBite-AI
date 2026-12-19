/*
 * FreshBite "My account" (F6 US4, UI-7, UI-9, UI-10). Plain JavaScript, no framework, no build step.
 *
 * Progressive enhancement: the form works without this file (it posts, and the server answers 303
 * back to the page with "Your details are saved." or the page again with the errors). With it, the
 * same form is sent in the background (fetch + the form's own CSRF token) and the answer is JSON
 * (contracts/account-routes.md "POST /account"). The server checks every rule and sends every
 * message; nothing is checked here. The page never scrolls by itself.
 */
(function () {
    'use strict';

    var BUSY_LABEL = 'Saving…';
    var FALLBACK_ERROR = 'Something went wrong. Please try again.';
    var FIELDS = ['name', 'mobile', 'defaultAddress'];

    var form = document.querySelector('[data-account-form]');
    if (!form || !window.fetch || !window.FormData) {
        return;                                   // plain form post (works without JavaScript)
    }
    var button = form.querySelector('[data-save-details]');
    var status = form.querySelector('[data-account-status]');
    var idleLabel = button.textContent;
    var busy = false;

    function setBusy(on) {
        busy = on;
        button.classList.toggle('is-busy', on);
        if (on) {
            button.setAttribute('aria-busy', 'true');
            button.setAttribute('aria-disabled', 'true');
            button.textContent = BUSY_LABEL;
        } else {
            button.removeAttribute('aria-busy');
            button.removeAttribute('aria-disabled');
            button.textContent = idleLabel;
        }
    }

    function clearErrors() {
        FIELDS.forEach(function (name) {
            var field = form.querySelector('[data-field="' + name + '"]');
            var input = document.getElementById(name);
            var error = document.getElementById(name + '-error');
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
        status.textContent = '';
    }

    function showFieldError(name, text) {
        var field = form.querySelector('[data-field="' + name + '"]');
        var input = document.getElementById(name);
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

    function showSaved(answer) {
        // The stored values, cleaned up by the server (e.g. the mobile as +9715…).
        document.getElementById('name').value = answer.name || '';
        document.getElementById('mobile').value = answer.mobile || '';
        document.getElementById('defaultAddress').value = answer.defaultAddress || '';
        status.textContent = answer.message;
    }

    function showErrors(answer) {
        var first = null;
        var fieldErrors = answer.fieldErrors || {};
        FIELDS.forEach(function (name) {
            if (fieldErrors[name]) {
                var input = showFieldError(name, fieldErrors[name]);
                first = first || input;
            }
        });
        if (first) {
            first.focus({ preventScroll: true });  // the first wrong field, without moving the page
        }
    }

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
        }, 3000);
    }

    form.addEventListener('submit', function (event) {
        event.preventDefault();
        if (busy) {
            return;                               // a second press while waiting does nothing
        }
        setBusy(true);
        fetch(form.action, {
            method: 'POST',
            body: new FormData(form),             // the typed values and the hidden _csrf
            headers: { 'X-Requested-With': 'fetch', 'Accept': 'application/json' },
            credentials: 'same-origin'
        }).then(function (response) {
            var type = response.headers.get('Content-Type') || '';
            if (type.indexOf('application/json') === -1) {
                setBusy(false);
                form.submit();                    // not our JSON (e.g. logged out): the plain path decides
                return;
            }
            return response.json().then(function (answer) {
                if (answer.redirect) {
                    window.location.assign(answer.redirect);
                    return;
                }
                setBusy(false);
                clearErrors();
                if (answer.saved) {
                    showSaved(answer);
                } else {
                    showErrors(answer);
                }
            });
        }).catch(function () {
            setBusy(false);
            toast(FALLBACK_ERROR);
        });
    });
}());
