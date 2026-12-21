/*
 * FreshBite menu (F1, UI-5, UI-9). Plain JavaScript, no framework, no build step.
 *
 * Search and category chips filter the dishes in place, with the same rule as the server
 * (MenuService: trimmed, lower case, at most 100 characters, "contains", and the chosen category):
 * - typing filters 150 ms after the last key; the Search button and a chip click filter at once;
 * - cards and category sections that don't match get `hidden`; the count (a polite live region),
 *   the no-match card and the too-long message follow;
 * - the chosen chip gets aria-current="page";
 * - the address is replaced (history.replaceState), so a reload shows the same dishes.
 * Nothing scrolls by itself and the focus stays where it is (UI-9). Without JavaScript the same
 * form and chip links load the menu again, filtered by the server.
 */
(function () {
    'use strict';

    var TYPING_DELAY_MS = 150;
    var MAX_SEARCH_LENGTH = 100;

    var form = document.querySelector('[data-menu-search]');
    var input = form && form.querySelector('input[name="q"]');
    if (!input) {
        return;
    }

    var nav = document.querySelector('.category-nav');
    var chips = nav ? Array.prototype.slice.call(nav.querySelectorAll('a.chip[data-category]')) : [];
    var cards = Array.prototype.slice.call(document.querySelectorAll('[data-dish][data-search]'));
    var sections = Array.prototype.slice.call(document.querySelectorAll('[data-menu-section]'));
    var count = document.querySelector('[data-menu-count]');
    var noMatch = document.querySelector('[data-no-match]');
    var noMatchText = noMatch && noMatch.querySelector('[data-no-match-text]');
    var template = noMatch ? noMatch.getAttribute('data-template') : '';
    var tooLong = document.querySelector('[data-search-error]');
    var categoryInput = form.querySelector('input[name="category"]');
    var category = categoryInput ? categoryInput.value : '';
    var timer = null;

    // The chip bar sticks right under the header's real height (it wraps onto two rows on phones).
    // No scrolling: only a number.
    var header = document.querySelector('.site-header');
    function stickBelowHeader() {
        if (header) {
            document.documentElement.style.setProperty('--fb-sticky-top', header.offsetHeight + 'px');
        }
    }
    stickBelowHeader();
    window.addEventListener('resize', stickBelowHeader);

    function countText(shown) {
        return shown === 1 ? '1 dish' : shown + ' dishes';
    }

    /** "/", "/?q=kosh", "/?category=mains" or "/?q=kosh&category=mains", like the server's links. */
    function address(query, key) {
        var params = new URLSearchParams();
        if (query) {
            params.set('q', query);
        }
        if (key) {
            params.set('category', key);
        }
        var search = params.toString();
        return window.location.pathname + (search ? '?' + search : '');
    }

    /** The search form sends the chosen category with the next search; none for "All". */
    function rememberCategory() {
        if (category && !categoryInput) {
            categoryInput = document.createElement('input');
            categoryInput.type = 'hidden';
            categoryInput.name = 'category';
            form.querySelector('.search__row').appendChild(categoryInput);
        }
        if (categoryInput) {
            if (category) {
                categoryInput.value = category;
            } else {
                categoryInput.parentNode.removeChild(categoryInput);
                categoryInput = null;
            }
        }
    }

    function apply() {
        var text = input.value.trim();
        var refused = text.length > MAX_SEARCH_LENGTH;
        var query = refused ? '' : text.toLowerCase();
        var kept = refused ? '' : text;
        var shown = 0;

        cards.forEach(function (card) {
            var inCategory = !category || card.getAttribute('data-category') === category;
            var match = inCategory && (query === '' || card.getAttribute('data-search').indexOf(query) !== -1);
            card.hidden = !match;
            if (match) {
                shown++;
            }
        });
        sections.forEach(function (section) {
            section.hidden = !section.querySelector('[data-dish]:not([hidden])');
        });

        chips.forEach(function (chip) {
            var key = chip.getAttribute('data-category');
            chip.setAttribute('href', address(kept, key));
            if (key === category) {
                chip.setAttribute('aria-current', 'page');
            } else {
                chip.removeAttribute('aria-current');
            }
        });

        // The Add forms carry the view too, in case one is ever sent without JavaScript.
        Array.prototype.forEach.call(document.querySelectorAll('form[data-cart-form="add"]'), function (add) {
            var q = add.querySelector('input[name="q"]');
            var c = add.querySelector('input[name="category"]');
            if (q) {
                q.value = kept;
            }
            if (c) {
                c.value = category;
            }
        });

        if (count) {
            var label = countText(shown);
            if (count.textContent !== label) {
                count.textContent = label;      // a polite live region: read out once it changes
            }
        }
        if (noMatch) {
            noMatch.hidden = shown !== 0 || cards.length === 0;
            if (noMatchText) {
                // A function as replacement, so "$&" in the typed text stays plain text.
                noMatchText.textContent = template.replace('%s', function () {
                    return kept;
                });
            }
        }
        if (tooLong) {
            tooLong.hidden = !refused;
        }
        if (refused) {
            input.setAttribute('aria-invalid', 'true');
        } else {
            input.removeAttribute('aria-invalid');
        }
        rememberCategory();
        history.replaceState(history.state, '', address(kept, category));
    }

    function now() {
        if (timer !== null) {
            clearTimeout(timer);
            timer = null;
        }
        apply();
    }

    input.addEventListener('input', function () {
        if (timer !== null) {
            clearTimeout(timer);
        }
        timer = setTimeout(function () {
            timer = null;
            apply();
        }, TYPING_DELAY_MS);
    });

    // The Search button (or Enter) filters at once, without loading the page again.
    form.addEventListener('submit', function (event) {
        event.preventDefault();
        now();
    });

    // A chip filters at once. The page stays where it is; the chip row may scroll sideways by
    // itself on phones, which the browser does, not this script.
    if (nav) {
        nav.addEventListener('click', function (event) {
            var chip = event.target.closest('a.chip[data-category]');
            if (!chip || event.ctrlKey || event.metaKey || event.shiftKey || event.button > 0) {
                return;                          // a new tab or window keeps the link's own address
            }
            event.preventDefault();
            category = chip.getAttribute('data-category');
            now();
        });
    }

    // "Clear search": empty box and "All", in place. The focus stays on the link.
    var clear = document.querySelector('[data-clear-search]');
    if (clear) {
        clear.addEventListener('click', function (event) {
            event.preventDefault();
            input.value = '';
            category = '';
            now();
        });
    }
}());
