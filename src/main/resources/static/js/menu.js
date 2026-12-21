/*
 * FreshBite menu (F1, UI-5, UI-9). Plain JavaScript, no framework, no build step.
 *
 * The category chips filter the dishes in place, with the same rule as the server
 * (MenuService: the chosen category, or "All"):
 * - a chip click filters at once;
 * - cards and category sections outside the chosen category get `hidden`; the count (a polite
 *   live region) follows;
 * - the chosen chip gets aria-current="page";
 * - the address is replaced (history.replaceState), so a reload shows the same dishes.
 * Nothing scrolls by itself and the focus stays where it is (UI-9). Without JavaScript the same
 * chip links load the menu again, filtered by the server.
 */
(function () {
    'use strict';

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

    var nav = document.querySelector('.category-nav');
    if (!nav) {
        return;                                  // "Our menu is being updated": no chips, no dishes
    }
    var chips = Array.prototype.slice.call(nav.querySelectorAll('a.chip[data-category]'));
    var cards = Array.prototype.slice.call(document.querySelectorAll('[data-dish][data-category]'));
    var sections = Array.prototype.slice.call(document.querySelectorAll('[data-menu-section]'));
    var count = document.querySelector('[data-menu-count]');
    var chosen = nav.querySelector('a.chip[aria-current="page"]');
    var category = chosen ? chosen.getAttribute('data-category') : '';

    function countText(shown) {
        return shown === 1 ? '1 dish' : shown + ' dishes';
    }

    /** "/" or "/?category=mains", like the server's chip links. */
    function address(key) {
        return window.location.pathname + (key ? '?category=' + encodeURIComponent(key) : '');
    }

    function apply() {
        var shown = 0;

        cards.forEach(function (card) {
            var match = !category || card.getAttribute('data-category') === category;
            card.hidden = !match;
            if (match) {
                shown++;
            }
        });
        sections.forEach(function (section) {
            section.hidden = !section.querySelector('[data-dish]:not([hidden])');
        });

        chips.forEach(function (chip) {
            if (chip.getAttribute('data-category') === category) {
                chip.setAttribute('aria-current', 'page');
            } else {
                chip.removeAttribute('aria-current');
            }
        });

        // The Add forms carry the category too, in case one is ever sent without JavaScript.
        Array.prototype.forEach.call(document.querySelectorAll('form[data-cart-form="add"]'), function (add) {
            var input = add.querySelector('input[name="category"]');
            if (input) {
                input.value = category;
            }
        });

        if (count) {
            var label = countText(shown);
            if (count.textContent !== label) {
                count.textContent = label;      // a polite live region: read out once it changes
            }
        }
        history.replaceState(history.state, '', address(category));
    }

    // A chip filters at once. The page stays where it is; the chip row may scroll sideways by
    // itself on phones, which the browser does, not this script.
    nav.addEventListener('click', function (event) {
        var chip = event.target.closest('a.chip[data-category]');
        if (!chip || event.ctrlKey || event.metaKey || event.shiftKey || event.button > 0) {
            return;                              // a new tab or window keeps the link's own address
        }
        event.preventDefault();
        category = chip.getAttribute('data-category');
        apply();
    });
}());
