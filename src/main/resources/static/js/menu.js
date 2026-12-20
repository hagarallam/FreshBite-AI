/*
 * FreshBite menu: marks the category chip of the section being read (UI-5).
 * Plain JavaScript, no framework, no build step.
 *
 * It only changes how a chip looks (aria-current="location"); it never scrolls the page or the
 * chip bar (UI-9). Without JavaScript, or in a browser without IntersectionObserver, the chips
 * still jump to their section and simply none of them is marked.
 */
(function () {
    'use strict';

    if (!('IntersectionObserver' in window)) {
        return;
    }

    var nav = document.querySelector('.category-nav');
    if (!nav) {
        return;
    }

    var chips = {};
    var sections = [];
    Array.prototype.forEach.call(nav.querySelectorAll('a.chip[href^="#"]'), function (chip) {
        var section = document.getElementById(chip.getAttribute('href').slice(1));
        if (section) {
            chips[section.id] = chip;
            sections.push(section);
        }
    });
    if (sections.length === 0) {
        return;
    }

    // On phones the header wraps onto two rows (cart and "Account"), so the chip bar sticks right
    // under the header's real height instead of the one-row default. No scrolling: only a number.
    var header = document.querySelector('.site-header');
    function stickBelowHeader() {
        if (header) {
            document.documentElement.style.setProperty('--fb-sticky-top', header.offsetHeight + 'px');
        }
    }
    stickBelowHeader();
    window.addEventListener('resize', stickBelowHeader);

    var visible = {};

    function mark(id) {
        Object.keys(chips).forEach(function (key) {
            if (key === id) {
                chips[key].setAttribute('aria-current', 'location');
            } else {
                chips[key].removeAttribute('aria-current');
            }
        });
    }

    // The first section (in page order) inside the reading band below the sticky header and chips.
    function update() {
        for (var i = 0; i < sections.length; i++) {
            if (visible[sections[i].id]) {
                mark(sections[i].id);
                return;
            }
        }
    }

    function band() {
        var top = (header ? header.offsetHeight : 0) + nav.offsetHeight;
        return '-' + top + 'px 0px -55% 0px';
    }

    var observer = new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
            visible[entry.target.id] = entry.isIntersecting;
        });
        update();
    }, { rootMargin: band(), threshold: 0 });

    sections.forEach(function (section) {
        observer.observe(section);
    });

    // A tapped chip is marked at once, before its section reaches the band.
    nav.addEventListener('click', function (event) {
        var chip = event.target.closest('a.chip');
        if (chip) {
            mark(chip.getAttribute('href').slice(1));
        }
    });
}());
