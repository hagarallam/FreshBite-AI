/*
 * FreshBite staff pages (F5). Plain JavaScript, no framework, no build step (research.md R10-R12).
 *
 * Progressive enhancement: every staff form works without this file (it posts and the server
 * answers with a redirect). With it, the same form is sent in the background (fetch + the form's
 * own CSRF token) and only the changed part of the page is redrawn: no reload, and the page never
 * scrolls by itself (UI-9). The server checks every rule and sends back every text; nothing is
 * decided here.
 */
(function () {
    'use strict';

    var CHECK_EVERY_MS = 30000;
    var SAVED_MS = 1500;
    var FALLBACK_ERROR = 'Something went wrong. Please try again.';

    // ---------- talking to the server ----------

    /** Sends a form in the background. Resolves to {status, json}; a 401 reloads the page (login). */
    function postForm(form, action) {
        return fetch(action || form.action, {
            method: 'POST',
            body: new FormData(form),            // includes the hidden _csrf token
            headers: { 'X-Requested-With': 'fetch', 'Accept': 'application/json' },
            credentials: 'same-origin'
        }).then(function (response) {
            if (response.status === 401) {
                window.location.reload();         // the session ended: the server shows the login
                throw new Error('Logged out');
            }
            var type = response.headers.get('Content-Type') || '';
            if (type.indexOf('application/json') === -1) {
                throw new Error('Unexpected answer ' + response.status);
            }
            return response.json().then(function (json) {
                return { status: response.status, json: json };
            });
        });
    }

    function setBusy(button, busyText) {
        if (!button) {
            return;
        }
        if (!button.hasAttribute('data-idle-text')) {
            button.setAttribute('data-idle-text', button.textContent);
        }
        button.textContent = busyText || button.getAttribute('data-busy-text') || button.textContent;
        button.disabled = true;
        button.setAttribute('aria-busy', 'true');
    }

    function clearBusy(button) {
        if (!button) {
            return;
        }
        if (button.hasAttribute('data-idle-text')) {
            button.textContent = button.getAttribute('data-idle-text');
        }
        button.disabled = false;
        button.removeAttribute('aria-busy');
    }

    function showMessage(box, text) {
        if (!box) {
            return;
        }
        box.textContent = '';
        if (text) {
            var alert = document.createElement('p');
            alert.className = 'alert';
            alert.setAttribute('role', 'alert');
            alert.textContent = text;
            box.appendChild(alert);
        }
    }

    // ---------- login (US1) ----------

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (form.matches && form.matches('[data-login-form]')) {
            // A normal post: the button only says "Logging in…" while the browser waits.
            var button = form.querySelector('button[type="submit"]');
            setTimeout(function () { setBusy(button); }, 0);
        }
    });

    // ---------- add a dish (feature 008) ----------

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (form.matches && form.matches('[data-add-dish-form]') && !event.defaultPrevented) {
            // A normal post: the button only says "Adding…" while the browser waits (contract).
            // Checked after every listener ran: a refused photo (too large) sends nothing.
            var button = form.querySelector('button[type="submit"]');
            setTimeout(function () {
                if (!event.defaultPrevented) {
                    setBusy(button);
                }
            }, 0);
        }
    });

    // ---------- new-orders check (US2, research.md R12) ----------

    function startNewOrdersCheck() {
        var page = document.querySelector('[data-seen-count]');
        var notice = document.querySelector('[data-new-orders]');
        if (!page || !notice || !window.fetch) {
            return;
        }
        var seen = page.getAttribute('data-seen-count');
        var timer = setTimeout(check, CHECK_EVERY_MS);
        var stopped = false;

        function stop() {
            stopped = true;
            clearTimeout(timer);
        }

        function next() {
            if (!stopped) {
                timer = setTimeout(check, CHECK_EVERY_MS);   // also while the tab is in the background
            }
        }

        function showNotice() {
            if (!notice.firstChild) {
                var link = document.createElement('a');
                link.href = '/admin/orders';
                link.textContent = notice.getAttribute('data-notice-text');
                notice.appendChild(link);
            }
            notice.hidden = false;                // role="status": read out once, the page does not move
        }

        function check() {
            fetch('/admin/orders/check?seen=' + encodeURIComponent(seen), {
                headers: { 'X-Requested-With': 'fetch', 'Accept': 'application/json' },
                credentials: 'same-origin'
            }).then(function (response) {
                if (response.status === 401) {
                    stop();                       // logged out: no more checks
                    return null;
                }
                return response.ok ? response.json() : null;
            }).then(function (json) {
                if (json && json.newOrders) {
                    showNotice();
                    stop();
                } else {
                    next();
                }
            }).catch(function () {
                next();                           // a failed check is tried again in 30 s
            });
        }
    }

    // ---------- order actions (US3, research.md R10, R11) ----------

    function redrawRow(container, state) {
        var row = container.closest('[data-order-row]') || document;
        var pill = row.querySelector('[data-status-pill]');
        if (pill && state.status) {
            pill.textContent = state.status;
            pill.className = pill.className.replace(/status-pill--[a-z-]+/, 'status-pill--' + state.statusClass);
        }
        var statusForm = container.querySelector('[data-status-form]');
        if (statusForm) {
            if (state.next) {
                statusForm.querySelector('input[name="target"]').value = state.next.target;
                var button = statusForm.querySelector('button');
                button.setAttribute('data-idle-text', state.next.label);
                button.textContent = state.next.label;
            } else {
                statusForm.remove();
            }
        }
        if (!state.canCancel) {
            var cancel = container.querySelector('[data-cancel-link]');
            if (cancel) {
                cancel.remove();
            }
        }
    }

    function sendAction(form, action, container) {
        var button = form.querySelector('button[type="submit"]');
        var message = container.querySelector('[data-actions-message]');
        container.setAttribute('aria-busy', 'true');
        setBusy(button, 'Updating…');
        return postForm(form, action).then(function (answer) {
            clearBusy(button);
            container.removeAttribute('aria-busy');
            showMessage(message, answer.json.ok ? '' : answer.json.message);
            if (answer.json.status) {
                redrawRow(container, answer.json);
            }
        }).catch(function () {
            clearBusy(button);
            container.removeAttribute('aria-busy');
            showMessage(message, FALLBACK_ERROR);
        });
    }

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (!form.matches || !form.matches('[data-status-form]') || !window.fetch) {
            return;
        }
        event.preventDefault();
        sendAction(form, form.action, form.closest('[data-order-actions]'));
    });

    function setUpCancelDialog() {
        var dialog = document.querySelector('[data-cancel-dialog]');
        if (!dialog || typeof dialog.showModal !== 'function' || !window.fetch) {
            return;                               // without <dialog>, the link opens the question page
        }
        var title = dialog.querySelector('[data-cancel-title]');
        var form = dialog.querySelector('[data-cancel-form]');
        var no = dialog.querySelector('[data-cancel-no]');
        var opener = null;

        document.addEventListener('click', function (event) {
            var link = event.target.closest && event.target.closest('[data-cancel-link]');
            if (!link) {
                return;
            }
            event.preventDefault();
            opener = link;
            title.textContent = link.getAttribute('data-cancel-question');
            form.setAttribute('data-action', link.getAttribute('data-cancel-action'));
            dialog.showModal();
            no.focus();                           // "No" first: the safe answer (research.md R11)
        });

        no.addEventListener('click', function () {
            dialog.close();
        });

        dialog.addEventListener('close', function () {
            if (opener && document.body.contains(opener)) {
                opener.focus();
            }
        });

        form.addEventListener('submit', function (event) {
            event.preventDefault();
            var container = opener.closest('[data-order-actions]');
            var action = form.getAttribute('data-action');
            dialog.close();
            sendAction(form, action, container).then(function () {
                var first = container.querySelector('button, a');
                if (first) {
                    first.focus();
                }
            });
        });
    }

    // ---------- dish edits (US4) ----------

    function showFieldErrors(form, errors, names) {
        (names || ['price', 'stock', 'visible']).forEach(function (name) {
            var input = form.querySelector('[name="' + name + '"]');
            var box = form.querySelector('[data-field-error="' + name + '"]');
            var text = errors && errors[name];
            if (box) {
                box.textContent = text || '';
                box.hidden = !text;
            }
            if (input) {
                if (text) {
                    input.setAttribute('aria-invalid', 'true');
                    if (box) {
                        input.setAttribute('aria-describedby', box.id);
                    }
                } else {
                    input.removeAttribute('aria-invalid');
                    input.removeAttribute('aria-describedby');
                }
            }
        });
    }

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (!form.matches || !form.matches('[data-dish-form]') || !window.fetch) {
            return;
        }
        event.preventDefault();
        var button = form.querySelector('button[type="submit"]');
        var card = form.closest('[data-dish-card]');
        var message = form.querySelector('[data-form-message]');
        setBusy(button);
        postForm(form).then(function (answer) {
            clearBusy(button);
            var json = answer.json;
            if (!json.ok) {
                showFieldErrors(form, json.fieldErrors);
                showMessage(message, json.fieldErrors ? '' : (json.message || FALLBACK_ERROR));
                var first = form.querySelector('[aria-invalid="true"]');
                if (first) {
                    first.focus({ preventScroll: true });
                }
                return;
            }
            showFieldErrors(form, null);
            showMessage(message, '');
            form.querySelector('[name="price"]').value = json.price;
            form.querySelector('[name="stock"]').value = json.stock;
            if (card) {
                card.querySelector('[data-badge-hidden]').hidden = json.visible;
                card.querySelector('[data-badge-sold-out]').hidden = !json.soldOut;
            }
            button.textContent = 'Saved ✓';
            button.classList.add('is-saved');
            setTimeout(function () {
                button.textContent = button.getAttribute('data-idle-text');
                button.classList.remove('is-saved');
            }, SAVED_MS);
        }).catch(function () {
            clearBusy(button);
            showMessage(message, FALLBACK_ERROR);
        });
    });

    // ---------- dish photos (feature 008, User Stories 2 and 3) ----------

    var MAX_PHOTO_BYTES = 10485760;
    var PHOTO_TOO_LARGE = 'The photo must be 10 MB or smaller.';

    /**
     * True when the chosen file is over 10 MB: the message goes under the Photo field and focus goes
     * to the field, so nothing big is ever sent (research.md R6). The server checks again.
     */
    function photoTooLarge(form) {
        var input = form.querySelector('input[type="file"][name="photo"]');
        var file = input && input.files && input.files[0];
        if (file && file.size > MAX_PHOTO_BYTES) {
            showFieldErrors(form, { photo: PHOTO_TOO_LARGE }, ['photo']);
            input.focus({ preventScroll: true });
            return true;
        }
        return false;
    }

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (form.matches && form.matches('[data-add-dish-form]') && photoTooLarge(form)) {
            event.preventDefault();               // nothing is sent; "Adding…" is not shown
        }
    });

    /** The add form: a square preview of the chosen file, made in the browser (nothing is sent). */
    function setUpPhotoPreview() {
        var input = document.querySelector('[data-photo-input]');
        var box = document.querySelector('[data-photo-preview]');
        var image = box && box.querySelector('[data-photo-preview-image]');
        if (!input || !image || !window.URL || typeof URL.createObjectURL !== 'function') {
            return;
        }
        var shown = null;
        input.addEventListener('change', function () {
            if (shown) {
                URL.revokeObjectURL(shown);       // the previous preview is freed when the file changes
                shown = null;
            }
            var file = input.files && input.files[0];
            if (!file) {
                image.removeAttribute('src');
                box.hidden = true;
                return;
            }
            shown = URL.createObjectURL(file);
            image.src = shown;                    // object-fit: cover shows the centre square
            box.hidden = false;
        });
    }

    /** Redraws a card's photo and "Remove photo" from the server's answer. */
    function showPhoto(card, json) {
        var image = card.querySelector('[data-photo-image]');
        if (image) {
            image.src = json.photoUrl || image.getAttribute('data-placeholder');
        }
        var remove = card.querySelector('[data-photo-remove]');
        if (remove) {
            remove.hidden = !json.hasUploadedPhoto;
        }
    }

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (!form.matches || !form.matches('[data-photo-form]') || !window.fetch) {
            return;
        }
        event.preventDefault();
        var button = form.querySelector('button[type="submit"]');
        var card = form.closest('[data-dish-card]');
        var message = form.querySelector('[data-photo-message]');
        message.textContent = '';
        if (photoTooLarge(form)) {
            return;                               // nothing is sent
        }
        setBusy(button);
        postForm(form).then(function (answer) {
            clearBusy(button);
            var json = answer.json;
            if (!json.ok) {
                showFieldErrors(form, json.fieldErrors, ['photo']);
                message.textContent = json.fieldErrors ? '' : FALLBACK_ERROR;
                return;                           // the card keeps its old photo
            }
            showFieldErrors(form, null, ['photo']);
            form.reset();
            showPhoto(card, json);
            message.textContent = json.message;   // role="status": read out, the page does not move
        }).catch(function () {
            clearBusy(button);
            message.textContent = FALLBACK_ERROR;
        });
    });

    /** "Remove photo" asks in a dialog, like Cancel on orders; without <dialog> the link opens a page. */
    function setUpPhotoDialog() {
        var dialog = document.querySelector('[data-photo-dialog]');
        if (!dialog || typeof dialog.showModal !== 'function' || !window.fetch) {
            return;
        }
        var title = dialog.querySelector('[data-photo-dialog-title]');
        var form = dialog.querySelector('[data-photo-dialog-form]');
        var no = dialog.querySelector('[data-photo-dialog-no]');
        var opener = null;

        document.addEventListener('click', function (event) {
            var link = event.target.closest && event.target.closest('[data-photo-remove]');
            if (!link) {
                return;
            }
            event.preventDefault();
            opener = link;
            title.textContent = link.getAttribute('data-remove-question');   // "Remove the photo of [item]?"
            form.setAttribute('data-action', link.getAttribute('href'));
            dialog.showModal();
            no.focus();                           // "No" first: the safe answer
        });

        no.addEventListener('click', function () {
            dialog.close();
        });

        dialog.addEventListener('close', function () {
            if (opener && !opener.hidden) {
                opener.focus();                   // "No" and Escape: back to the link
            }
        });

        form.addEventListener('submit', function (event) {
            event.preventDefault();
            var card = opener.closest('[data-dish-card]');
            var message = card.querySelector('[data-photo-message]');
            var upload = card.querySelector('[data-photo-form] button[type="submit"]');
            var action = form.getAttribute('data-action');
            dialog.close();
            message.textContent = '';
            postForm(form, action).then(function (answer) {
                if (!answer.json.ok) {
                    message.textContent = FALLBACK_ERROR;
                    return;
                }
                showPhoto(card, answer.json);    // the sample photo or the category placeholder
                message.textContent = answer.json.message || '';
                if (opener.hidden && upload) {
                    upload.focus({ preventScroll: true });
                }
            }).catch(function () {
                message.textContent = FALLBACK_ERROR;   // the card keeps its photo
            });
        });
    }

    // ---------- customer password reset (F6 US7, research.md R13) ----------

    function showEmailError(form, text) {
        var input = form.querySelector('[name="email"]');
        var box = form.querySelector('[data-field-error="email"]');
        box.textContent = text || '';
        box.hidden = !text;
        if (text) {
            input.setAttribute('aria-invalid', 'true');
            input.setAttribute('aria-describedby', box.id);
            input.focus({ preventScroll: true });
        } else {
            input.removeAttribute('aria-invalid');
            input.removeAttribute('aria-describedby');
        }
    }

    function setUpCustomerReset() {
        var lookup = document.querySelector('[data-reset-lookup-form]');
        var dialog = document.querySelector('[data-reset-dialog]');
        if (!lookup || !dialog || typeof dialog.showModal !== 'function' || !window.fetch) {
            return;                               // without <dialog>, the plain question page is used
        }
        var question = dialog.querySelector('[data-reset-question]');
        var form = dialog.querySelector('[data-reset-form]');
        var email = dialog.querySelector('[data-reset-email]');
        var no = dialog.querySelector('[data-reset-no]');
        var result = document.querySelector('[data-reset-result]');
        var findButton = lookup.querySelector('button[type="submit"]');

        lookup.addEventListener('submit', function (event) {
            event.preventDefault();
            setBusy(findButton);
            result.textContent = '';
            postForm(lookup).then(function (answer) {
                clearBusy(findButton);
                if (!answer.json.found) {
                    showEmailError(lookup, answer.json.message);
                    return;
                }
                showEmailError(lookup, '');
                question.textContent = answer.json.question;
                email.value = answer.json.email;
                dialog.showModal();
                no.focus();                       // "No" first: the safe answer
            }).catch(function () {
                clearBusy(findButton);
                lookup.submit();                  // not our JSON: the plain form path takes over
            });
        });

        no.addEventListener('click', function () {
            dialog.close();
        });

        dialog.addEventListener('close', function () {
            findButton.focus({ preventScroll: true });
        });

        form.addEventListener('submit', function (event) {
            event.preventDefault();
            var yes = form.querySelector('button[type="submit"]');
            setBusy(yes, 'Resetting…');
            postForm(form).then(function (answer) {
                clearBusy(yes);
                dialog.close();
                if (answer.json.reset) {
                    lookup.reset();
                    result.textContent = answer.json.message;    // shown once, read out by role="status"
                } else {
                    showEmailError(lookup, answer.json.message);
                }
            }).catch(function () {
                clearBusy(yes);
                dialog.close();
                result.textContent = FALLBACK_ERROR;
            });
        });
    }

    startNewOrdersCheck();
    setUpCancelDialog();
    setUpPhotoPreview();
    setUpPhotoDialog();
    setUpCustomerReset();
}());
