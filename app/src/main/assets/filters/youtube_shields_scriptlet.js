/**
 * A/F YouTube runtime scriptlet.
 * Sanitizes player ad payloads, skips client/SABR ads, applies OLED/Dark/Light CSS,
 * tracks SponsorBlock segments, and synchronizes playback geometry with native host.
 */
(function () {
    'use strict';

    if (window.__AF_YOUTUBE_SHIELDS_INITIALIZED__) {
        if (typeof window.__af_reinit_shields === 'function') {
            window.__af_reinit_shields();
        }
        return;
    }
    window.__AF_YOUTUBE_SHIELDS_INITIALIZED__ = true;

    window.__af_shields_enabled = window.__af_shields_enabled !== undefined ? !!window.__af_shields_enabled : true;
    window.__af_cosmetic_enabled = window.__af_cosmetic_enabled !== undefined ? !!window.__af_cosmetic_enabled : true;
    window.__af_sponsorblock_enabled = window.__af_sponsorblock_enabled !== undefined ? !!window.__af_sponsorblock_enabled : true;
    window.__af_desktop_mode = window.__af_desktop_mode !== undefined ? !!window.__af_desktop_mode : false;
    window.__af_pip_active = false;
    window.__af_current_theme = window.__af_current_theme || 'OLED_DARK';
    window.__af_preferred_quality = window.__af_preferred_quality || 'highres';
    window.__af_preferred_speed = window.__af_preferred_speed || 1.0;

    function sendToNative(payload) {
        try {
            if (window.afBridge && typeof window.afBridge.postMessage === 'function') {
                window.afBridge.postMessage(JSON.stringify(payload));
            }
        } catch (e) { }
    }

    function notifyAdBlocked(reason, domain, category) {
        sendToNative({
            type: 'ad_blocked',
            reason: String(reason || ''),
            domain: String(domain || 'm.youtube.com'),
            category: String(category || 'ADVERTISEMENT')
        });
    }

    function triggerHaptic() {
        sendToNative({ type: 'haptic' });
    }

    function isElementTrulyVisible(el) {
        if (!el) return false;
        try {
            if (el.offsetWidth === 0 && el.offsetHeight === 0) return false;
            const style = window.getComputedStyle(el);
            return style.display !== 'none' && style.visibility !== 'hidden' && style.opacity !== '0';
        } catch (e) {
            return false;
        }
    }

    function firstTrulyVisibleElement(selector, rootNode, minWidth, minHeight) {
        const scope = rootNode || document;
        const list = scope.querySelectorAll(selector);
        const minW = minWidth || 1;
        const minH = minHeight || 1;
        for (let i = 0; i < list.length; i++) {
            const el = list[i];
            if (isElementTrulyVisible(el)) {
                const r = el.getBoundingClientRect();
                if (r.width >= minW && r.height >= minH) {
                    return el;
                }
            }
        }
        return null;
    }

    function isShortsLocation() {
        const pathname = window.location.pathname || '';
        if (pathname.startsWith('/shorts')) return true;
        if (pathname.startsWith('/watch') || pathname.startsWith('/results')) return false;
        const bodyShorts = !!(document.body && (
            document.body.classList.contains('page-shorts') ||
            document.body.classList.contains('shorts-carousel')
        ));
        if (bodyShorts) return true;
        return !!firstTrulyVisibleElement(
            'ytm-shorts-player, ytm-reel-video-renderer, reel-video-in-sequence, ytd-shorts, ytd-reel-video-renderer, .reel-player-overlay-main-content',
            document, 120, 200
        );
    }

    function updatePageContextClasses() {
        try {
            const root = document.documentElement;
            if (!root) return false;
            const isDesktop = !!(window.__af_desktop_mode || window.location.hostname === 'www.youtube.com');
            root.classList.toggle('af-desktop-mode', isDesktop);
            const isShorts = isShortsLocation();
            root.classList.toggle('af-shorts-page', isShorts);
            const pathname = window.location.pathname || '';
            const isWatch = pathname.startsWith('/watch') && !isShorts;
            root.classList.toggle('af-watch-page', isWatch);
            if (!isWatch && !isShorts) {
                root.classList.remove('af-ad-active');
                root.classList.remove('af-pseudo-fullscreen');
                if (document.body) document.body.classList.remove('af-pseudo-fullscreen');
                if (!document.fullscreenElement && !document.webkitFullscreenElement) {
                    root.classList.remove('af-fullscreen-extended');
                    if (document.body) document.body.classList.remove('af-fullscreen-extended');
                }
                if (!document.querySelector('ytm-watch')) {
                    root.classList.remove('sticky-player');
                    root.classList.remove('watch-scroll');
                }
            }
            return isShorts;
        } catch (e) {
            return false;
        }
    }
    if (document.documentElement) {
        updatePageContextClasses();
    }

    function getPrimaryVideo() {
        return document.querySelector('#movie_player video.html5-main-video') ||
            document.querySelector('ytm-shorts-player video, ytm-reel-video-renderer video') ||
            document.querySelector('video.html5-main-video') ||
            document.querySelector('video');
    }

    window.__af_set_shields_enabled = function (enabled) {
        window.__af_shields_enabled = !!enabled;
        applyCurrentTheme();
    };

    window.__af_set_cosmetic_enabled = function (enabled) {
        window.__af_cosmetic_enabled = !!enabled;
        applyCurrentTheme();
    };

    window.__af_set_desktop_mode = function (enabled) {
        window.__af_desktop_mode = !!enabled;
        ensureDesktopViewport();
    };

    window.__af_set_theme = function (theme) {
        if (!theme) return;
        window.__af_current_theme = theme;
        applyCurrentTheme();
    };

    function ensureDesktopViewport() {
        try {
            const isDesktop = !!(window.__af_desktop_mode || window.location.hostname === 'www.youtube.com');
            if (!isDesktop) return;
            const headOrRoot = document.head || document.documentElement;
            if (!headOrRoot) return;
            let vp = document.querySelector('meta[name="viewport"]');
            if (!vp) {
                vp = document.createElement('meta');
                vp.name = 'viewport';
                headOrRoot.appendChild(vp);
            }
            if (vp.getAttribute('content') !== 'width=1120') {
                vp.setAttribute('content', 'width=1120');
            }
        } catch (e) { }
    }

    function applyCurrentTheme() {
        try {
            const root = document.documentElement;
            if (!root) return;
            ensureDesktopViewport();
            const themeName = window.__af_current_theme || 'OLED_DARK';
            const isLight = themeName === 'LIGHT';
            const isStandardDark = themeName === 'DARK';
            const bgColor = isLight ? '#FFFFFF' : (isStandardDark ? '#0F0F11' : '#000000');

            if (isLight) {
                if (root.hasAttribute('dark')) {
                    root.removeAttribute('dark');
                }
                root.style.colorScheme = 'light';
                if (document.body && document.body.style.backgroundColor !== 'rgb(255, 255, 255)') {
                    document.body.style.backgroundColor = '#FFFFFF';
                }
            } else {
                if (root.getAttribute('dark') !== 'true') {
                    root.setAttribute('dark', 'true');
                }
                root.style.colorScheme = 'dark';
                if (document.body && document.body.style.backgroundColor !== bgColor) {
                    document.body.style.backgroundColor = bgColor;
                }
            }

            const headOrRoot = document.head || root;
            if (!headOrRoot) return;

            let style = document.getElementById('af-style-fixes');
            if (!style) {
                style = document.createElement('style');
                style.id = 'af-style-fixes';
                headOrRoot.appendChild(style);
            }

            const shieldsKey = window.__af_shields_enabled ? '1' : '0';
            const cosmeticKey = window.__af_cosmetic_enabled ? '1' : '0';
            const desktopKey = window.__af_desktop_mode ? '1' : '0';
            const applyKey = themeName + '_' + bgColor + '_' + shieldsKey + '_' + cosmeticKey + '_' + desktopKey;
            if (style.__currentAppliedKey === applyKey) {
                return;
            }
            style.__currentAppliedKey = applyKey;

            const themePaletteCss = isLight ? `
                :root, html:not([dark]), html:not([dark]) body, html:not([dark]) ytm-app, html:not([dark]) ytd-app {
                    color-scheme: light !important;
                    background-color: #FFFFFF !important;
                    color: #111113 !important;
                    --yt-spec-base-background: #FFFFFF !important;
                    --yt-spec-raised-background: #FFFFFF !important;
                    --yt-spec-menu-background: #FFFFFF !important;
                    --yt-spec-inverted-background: #111113 !important;
                    --yt-spec-general-background-a: #F5F5F7 !important;
                    --yt-spec-general-background-b: #EFEFF4 !important;
                    --yt-spec-additive-background: rgba(0, 0, 0, 0.05) !important;
                    --yt-spec-text-primary: #111113 !important;
                    --yt-spec-text-secondary: #58585E !important;
                    --yt-spec-text-disabled: #8E8E93 !important;
                    --yt-spec-text-primary-inverse: #FFFFFF !important;
                    --yt-spec-icon-active-other: #111113 !important;
                    --yt-spec-icon-inactive: #58585E !important;
                    --yt-spec-icon-disabled: #8E8E93 !important;
                    --yt-spec-badge-chip-background: rgba(0, 0, 0, 0.05) !important;
                    --yt-spec-button-chip-background-hover: rgba(0, 0, 0, 0.10) !important;
                    --yt-spec-10-percent-layer: rgba(0, 0, 0, 0.10) !important;
                    --yt-spec-outline: rgba(0, 0, 0, 0.10) !important;
                }
                html:not([dark]) ytm-mobile-topbar-renderer,
                html:not([dark]) ytm-pivot-bar-renderer,
                html:not([dark]) #header-bar {
                    background-color: #FFFFFF !important;
                    color: #111113 !important;
                }
                html:not([dark]) ytm-mobile-topbar-renderer yt-icon,
                html:not([dark]) ytm-mobile-topbar-renderer svg,
                html:not([dark]) ytm-pivot-bar-renderer yt-icon,
                html:not([dark]) ytm-pivot-bar-renderer svg,
                html:not([dark]) ytm-watch .watch-below-the-player,
                html:not([dark]) ytm-watch .slim-video-information-content,
                html:not([dark]) ytm-watch ytm-slim-video-metadata-section-renderer,
                html:not([dark]) ytm-watch ytm-item-section-renderer {
                    color: #111113 !important;
                }
            ` : `
                html[dark] {
                    color-scheme: dark !important;
                }
                html[dark] ytm-mobile-topbar-renderer,
                html[dark] ytm-pivot-bar-renderer,
                html[dark] #header-bar {
                    background-color: ${bgColor} !important;
                }
            `;

            const sponsoredFeedCss = (window.__af_shields_enabled && window.__af_cosmetic_enabled) ? `
                ytm-rich-item-renderer:has(.promoted-video-byline-container, .ytBadgeShapeAd, ytm-ad-slot-renderer),
                ytm-media-item:has(.promoted-video-byline-container, .ytBadgeShapeAd),
                ytm-ad-slot-renderer,
                ytd-ad-slot-renderer,
                ytm-promoted-sparkles-web-renderer,
                ytm-promoted-sparkles-text-search-web-renderer,
                ytm-promoted-video-renderer,
                ytm-companion-ad-renderer,
                ytm-companion-slot,
                ytm-merch-shelf-renderer,
                ytd-merch-shelf-renderer,
                ytm-shopping-shelf-renderer,
                ytm-statement-banner-renderer,
                ytm-paid-content-overlay-renderer,
                .ytp-ad-module,
                .ytp-ad-overlay-container,
                .ytp-ad-message-container,
                .ad-container,
                .ad-div {
                    display: none !important;
                    height: 0 !important;
                    margin: 0 !important;
                    padding: 0 !important;
                }
            ` : '';

            const promoCss = window.__af_shields_enabled ? `
                ytm-open-in-app-dialog,
                ytm-app-promo-renderer,
                a[aria-label="Open App" i],
                button[aria-label="Open App" i],
                ytm-button-renderer:has(a[aria-label="Open App" i]),
                [aria-label*="Open in App" i],
                .open-in-app,
                .ytm-open-in-app-dialog,
                ytd-banner-promo-renderer-background {
                    display: none !important;
                }
                html.af-ad-active video.html5-main-video {
                    opacity: 0 !important;
                    filter: brightness(0) !important;
                    pointer-events: none !important;
                }
                html.af-ad-active .ytp-ad-player-overlay,
                html.af-ad-active .ytp-ad-message-container,
                html.af-ad-active .ytp-ad-overlay-container,
                html.af-ad-active .ytp-ad-preview-container,
                html.af-ad-active .ytp-ad-text {
                    opacity: 0 !important;
                    visibility: hidden !important;
                    pointer-events: none !important;
                }
                ${sponsoredFeedCss}
            ` : '';

            const buildIsolatedViewportCss = function (rootClass, objectFit, hideExtraSelectors) {
                const p = 'html.' + rootClass;
                const extra = hideExtraSelectors ? (hideExtraSelectors + ',\n') : '';
                return `
                    ${p}, body.${rootClass}, ${p} body {
                        overflow: hidden !important;
                        background: #000000 !important;
                        margin: 0 !important;
                        padding: 0 !important;
                        width: 100vw !important;
                        height: 100vh !important;
                    }
                    ${p} .ytmDrawerLayoutContainerDrawerLayout,
                    ${p} ytm-drawer-layout,
                    ${p} [class*="DrawerLayout"],
                    ${p} ytm-mobile-topbar-renderer,
                    ${p} ytm-pivot-bar-renderer,
                    ${p} ytd-masthead,
                    ${p} #masthead-container,
                    ${p} #header-bar,
                    ${p} #app-header,
                    ${p} ytm-item-section-renderer,
                    ${p} .watch-below-the-player,
                    ${p} .player-controls-bottom,
                    ${p} .player-controls-top,
                    ${p} #player-control-overlay,
                    ${p} .ytp-chrome-bottom,
                    ${p} .ytp-chrome-top,
                    ${p} .ytm-miniplayer-ui,
                    ${extra}
                    ${p} ytm-single-column-watch-next-results-renderer > :not(#player-container-id) {
                        display: none !important;
                        visibility: hidden !important;
                    }
                    ${p} .player-size {
                        padding-bottom: 0 !important;
                        height: 100% !important;
                    }
                    ${p} #player-container-id,
                    ${p} #player,
                    ${p} #movie_player,
                    ${p} .html5-video-player,
                    ${p} .html5-video-container,
                    ${p} video {
                        position: fixed !important;
                        top: 0 !important;
                        left: 0 !important;
                        right: 0 !important;
                        bottom: 0 !important;
                        width: 100vw !important;
                        height: 100vh !important;
                        max-width: 100vw !important;
                        max-height: 100vh !important;
                        margin: 0 !important;
                        padding: 0 !important;
                        transform: none !important;
                        z-index: 2147483647 !important;
                        object-fit: ${objectFit} !important;
                        background: #000000 !important;
                    }
                `;
            };

            const isolatedViewportCss =
                buildIsolatedViewportCss('af-pip-mode', 'contain', '') +
                buildIsolatedViewportCss('af-inapp-miniplayer', 'cover',
                    'html.af-inapp-miniplayer ytm-watch > :not(#player-container-id),\n' +
                    'html.af-inapp-miniplayer .player-controls-content,\n' +
                    'html.af-inapp-miniplayer .ytm-autonav-overlay,\n' +
                    'html.af-inapp-miniplayer .ytp-unmute,\n' +
                    'html.af-inapp-miniplayer #af-sponsor-hud'
                );

            style.textContent = `
                html, body {
                    background-color: ${bgColor} !important;
                }
                ${themePaletteCss}
                html.af-watch-page:not(.af-desktop-mode):not(.af-search-active):not(.af-pip-mode):not(.af-inapp-miniplayer):not(.af-pseudo-fullscreen) ytm-mobile-topbar-renderer:not([mode="search"]),
                html.af-watch-page:not(.af-desktop-mode):not(.af-search-active):not(.af-pip-mode):not(.af-inapp-miniplayer):not(.af-pseudo-fullscreen) header.mobile-topbar-header:not([data-mode="search"]),
                html.af-watch-page:not(.af-desktop-mode):not(.af-search-active):not(.af-pip-mode):not(.af-inapp-miniplayer):not(.af-pseudo-fullscreen) #header-bar:not(:has([mode="search"])) {
                    display: none !important;
                    height: 0 !important;
                    min-height: 0 !important;
                }
                html.af-watch-page:not(.af-desktop-mode):not(.af-search-active):not(.af-pip-mode):not(.af-inapp-miniplayer):not(.af-pseudo-fullscreen) #player-container-id {
                    top: 0 !important;
                }
                html.af-watch-page:not(.af-desktop-mode):not(.af-search-active):not(.af-pip-mode):not(.af-inapp-miniplayer):not(.af-pseudo-fullscreen) ytm-watch,
                html.af-watch-page:not(.af-desktop-mode):not(.af-search-active):not(.af-pip-mode):not(.af-inapp-miniplayer):not(.af-pseudo-fullscreen) .page-container {
                    padding-top: 0 !important;
                    margin-top: 0 !important;
                }
                @media (orientation: portrait) {
                    html:not(.af-shorts-page) body:not(.page-shorts):not(.shorts-carousel) ytm-watch:not(.af-vertical-video) .player-container:not(.af-vertical-video) .player-size,
                    html:not(.af-shorts-page) body:not(.page-shorts):not(.shorts-carousel) ytm-watch:not(.af-vertical-video) #player.player-size {
                        padding-bottom: 56.25% !important;
                        position: relative !important;
                    }
                }
                html.af-shorts-page:not(.af-pip-mode) .player-container,
                html.af-shorts-page:not(.af-pip-mode) .player-container .player-size,
                html.af-shorts-page:not(.af-pip-mode) #player-container-id,
                html.af-shorts-page:not(.af-pip-mode) #player,
                html.af-shorts-page:not(.af-pip-mode) #movie_player {
                    padding-bottom: 0 !important;
                    height: 100% !important;
                }
                html.af-shorts-page:not(.af-pip-mode) #player-container-id {
                    top: 0 !important;
                    min-height: 100vh !important;
                }
                @media (orientation: landscape) {
                    html:not(.af-pseudo-fullscreen):not(.af-shorts-page) body:not(.page-shorts):not(.shorts-carousel) ytm-watch .player-container:not(.sticky-player) .player-size,
                    html:not(.af-pseudo-fullscreen):not(.af-shorts-page) body:not(.page-shorts):not(.shorts-carousel) ytm-watch #player.player-size {
                        padding-bottom: 0 !important;
                        height: 100vh !important;
                        max-height: 100vh !important;
                    }
                    html:not(.af-pseudo-fullscreen):not(.af-shorts-page) body:not(.page-shorts):not(.shorts-carousel) #movie_player {
                        height: 100% !important;
                        max-height: 100vh !important;
                    }
                }
                html:not(.af-shorts-page) body:not(.page-shorts):not(.shorts-carousel) #movie_player:not(.ytp-fullscreen) {
                    width: 100% !important;
                }
                html:not(.af-fullscreen-extended) #movie_player.ytp-fullscreen video.html5-main-video,
                html:not(.af-fullscreen-extended) .player-container:fullscreen video.html5-main-video,
                html:not(.af-fullscreen-extended) :fullscreen video.html5-main-video,
                html.af-pseudo-fullscreen:not(.af-fullscreen-extended) video.html5-main-video {
                    object-fit: contain !important;
                }
                html.af-fullscreen-extended #movie_player.ytp-fullscreen,
                html.af-fullscreen-extended .player-container:fullscreen,
                html.af-fullscreen-extended :fullscreen,
                html.af-pseudo-fullscreen.af-fullscreen-extended #movie_player {
                    width: 100% !important;
                    height: 100% !important;
                    overflow: hidden !important;
                }
                html.af-fullscreen-extended #movie_player.ytp-fullscreen .html5-video-container,
                html.af-fullscreen-extended :fullscreen .html5-video-container,
                html.af-pseudo-fullscreen.af-fullscreen-extended .html5-video-container {
                    width: 100% !important;
                    height: 100% !important;
                    display: flex !important;
                    align-items: center !important;
                    justify-content: center !important;
                }
                html.af-fullscreen-extended #movie_player.ytp-fullscreen video.html5-main-video,
                html.af-fullscreen-extended .player-container:fullscreen video.html5-main-video,
                html.af-fullscreen-extended :fullscreen video.html5-main-video,
                html.af-pseudo-fullscreen.af-fullscreen-extended video.html5-main-video {
                    width: 100% !important;
                    height: 100% !important;
                    max-width: none !important;
                    max-height: none !important;
                    left: 0 !important;
                    top: 0 !important;
                    object-fit: cover !important;
                    transform: none !important;
                }
                html.af-pseudo-fullscreen, html.af-pseudo-fullscreen body {
                    overflow: hidden !important;
                    background: #000000 !important;
                    margin: 0 !important;
                    padding: 0 !important;
                }
                html.af-pseudo-fullscreen .ytmDrawerLayoutContainerDrawerLayout,
                html.af-pseudo-fullscreen ytm-drawer-layout,
                html.af-pseudo-fullscreen [class*="DrawerLayout"],
                html.af-pseudo-fullscreen ytm-mobile-topbar-renderer,
                html.af-pseudo-fullscreen ytm-pivot-bar-renderer,
                html.af-pseudo-fullscreen ytd-masthead,
                html.af-pseudo-fullscreen #masthead-container,
                html.af-pseudo-fullscreen #header-bar,
                html.af-pseudo-fullscreen #app-header,
                html.af-pseudo-fullscreen .watch-below-the-player,
                html.af-pseudo-fullscreen ytm-item-section-renderer,
                html.af-pseudo-fullscreen ytd-watch-flexy #secondary,
                html.af-pseudo-fullscreen ytd-watch-flexy #below,
                html.af-pseudo-fullscreen ytd-miniplayer,
                html.af-pseudo-fullscreen tp-yt-app-drawer,
                html.af-pseudo-fullscreen ytd-watch-metadata,
                html.af-pseudo-fullscreen ytd-comments,
                html.af-pseudo-fullscreen ytm-single-column-watch-next-results-renderer > :not(#player-container-id) {
                    display: none !important;
                }
                html.af-pseudo-fullscreen ytd-watch-flexy,
                html.af-pseudo-fullscreen #columns,
                html.af-pseudo-fullscreen #primary,
                html.af-pseudo-fullscreen #primary-inner,
                html.af-pseudo-fullscreen #player.ytd-watch-flexy {
                    transform: none !important;
                    contain: none !important;
                }
                html.af-pseudo-fullscreen #player-container-id,
                html.af-pseudo-fullscreen #player,
                html.af-pseudo-fullscreen #movie_player {
                    position: fixed !important;
                    top: 0 !important;
                    left: 0 !important;
                    right: 0 !important;
                    bottom: 0 !important;
                    width: 100vw !important;
                    height: 100vh !important;
                    max-width: 100vw !important;
                    max-height: 100vh !important;
                    margin: 0 !important;
                    padding: 0 !important;
                    z-index: 2147483640 !important;
                    background: #000000 !important;
                }
                html.af-pseudo-fullscreen video.html5-main-video {
                    position: fixed !important;
                    top: 0 !important;
                    left: 0 !important;
                    width: 100vw !important;
                    height: 100vh !important;
                    max-width: 100vw !important;
                    max-height: 100vh !important;
                    transform: none !important;
                }
                #movie_player.ytp-fullscreen,
                .player-container:fullscreen #movie_player,
                :fullscreen #movie_player,
                html.af-pseudo-fullscreen #movie_player,
                html.af-fullscreen-extended #movie_player.ytp-fullscreen,
                html.af-fullscreen-extended .player-container:fullscreen #movie_player,
                html.af-fullscreen-extended :fullscreen #movie_player,
                html.af-fullscreen-extended.af-pseudo-fullscreen #movie_player {
                    height: 100vh !important;
                    max-height: 100vh !important;
                    bottom: 0px !important;
                    top: 0px !important;
                }
                #movie_player.ytp-fullscreen #ytp-caption-window-container,
                .player-container:fullscreen #ytp-caption-window-container,
                :fullscreen #ytp-caption-window-container,
                html.af-pseudo-fullscreen #ytp-caption-window-container,
                html.af-fullscreen-extended #ytp-caption-window-container {
                    position: absolute !important;
                    top: 0 !important;
                    bottom: 0 !important;
                    left: 0 !important;
                    right: 0 !important;
                    width: 100% !important;
                    height: 100% !important;
                    max-height: 100vh !important;
                    pointer-events: none !important;
                    z-index: 60 !important;
                    overflow: visible !important;
                }
                #movie_player.ytp-fullscreen .caption-window,
                .player-container:fullscreen .caption-window,
                :fullscreen .caption-window,
                html.af-pseudo-fullscreen .caption-window,
                html.af-fullscreen-extended .caption-window {
                    position: absolute !important;
                    left: 50% !important;
                    transform: translateX(-50%) !important;
                    margin-left: 0 !important;
                    margin-bottom: 0 !important;
                    bottom: 24px !important;
                    text-align: center !important;
                    max-width: 90vw !important;
                    width: auto !important;
                    z-index: 61 !important;
                    pointer-events: none !important;
                    transition: bottom 0.2s cubic-bezier(0, 0, 0.2, 1) !important;
                }
                #movie_player.ytp-fullscreen:not(.ytp-autohide):not(.ytp-hide-controls) .caption-window,
                .player-container:fullscreen:not(.ytp-autohide):not(.ytp-hide-controls) .caption-window,
                :fullscreen:not(.ytp-autohide):not(.ytp-hide-controls) .caption-window,
                html.af-pseudo-fullscreen #movie_player:not(.ytp-autohide):not(.ytp-hide-controls) .caption-window,
                html.af-fullscreen-extended #movie_player:not(.ytp-autohide):not(.ytp-hide-controls) .caption-window {
                    bottom: 78px !important;
                }
                .caption-window .ytp-caption-segment {
                    font-size: 16px !important;
                    line-height: 22px !important;
                    background-color: rgba(0, 0, 0, 0.82) !important;
                    color: #ffffff !important;
                    padding: 3px 8px !important;
                    border-radius: 4px !important;
                    box-decoration-break: clone !important;
                    -webkit-box-decoration-break: clone !important;
                    text-shadow: 0 1px 2px rgba(0, 0, 0, 0.9) !important;
                    display: inline !important;
                }
                ${isolatedViewportCss}
                ${promoCss}
            `;
        } catch (e) { }
    }
    if (document.documentElement) {
        applyCurrentTheme();
    }

    function injectBackgroundAndPipCapabilities(playabilityStatus) {
        if (!playabilityStatus || typeof playabilityStatus !== 'object' || playabilityStatus.errorScreen) return;
        try {
            playabilityStatus.backgroundability = {
                backgroundabilityRenderer: { backgroundable: true }
            };
            playabilityStatus.pictureInPicture = {
                pictureInPictureRenderer: { playableInPip: true }
            };
        } catch (e) { }
    }

    function cleanPlayerObject(obj) {
        if (!obj || typeof obj !== 'object') return;
        try {
            injectBackgroundAndPipCapabilities(obj.playabilityStatus);
            if (!window.__af_shields_enabled) return;

            // Preserve SSAP live ad stitching only on live streams; strip client/VOD ads even on SABR VOD responses
            const isLiveStream = !!(obj.videoDetails && obj.videoDetails.isLiveContent);
            if (isLiveStream) return;

            if (obj.adPlacements && obj.adPlacements.length > 0) {
                obj.adPlacements = [];
                notifyAdBlocked('Stripped adPlacements payload', 'youtube.com', 'ADVERTISEMENT');
            }
            if (obj.playerAds && obj.playerAds.length > 0) {
                obj.playerAds = [];
                notifyAdBlocked('Stripped playerAds payload', 'youtube.com', 'ADVERTISEMENT');
            }
            if (obj.adSlots && obj.adSlots.length > 0) {
                obj.adSlots = [];
                notifyAdBlocked('Stripped adSlots payload', 'youtube.com', 'ADVERTISEMENT');
            }
            if (obj.adBreakHeartbeatParams) {
                delete obj.adBreakHeartbeatParams;
            }
            if (obj.auxiliaryUi && obj.auxiliaryUi.messageRenderers &&
                obj.auxiliaryUi.messageRenderers.bkaEnforcementMessageViewModel) {
                delete obj.auxiliaryUi.messageRenderers.bkaEnforcementMessageViewModel;
                notifyAdBlocked('Stripped enforcement view model', 'youtube.com', 'COSMETIC_ELEMENT');
            }
        } catch (e) { }
    }

    function cleanAdProperties(obj) {
        if (!obj || typeof obj !== 'object') return;
        if (Array.isArray(obj)) {
            for (let i = 0; i < obj.length; i++) {
                if (obj[i] && typeof obj[i] === 'object') {
                    cleanPlayerObject(obj[i]);
                    if (obj[i].playerResponse) cleanPlayerObject(obj[i].playerResponse);
                }
            }
            return;
        }
        cleanPlayerObject(obj);
        if (obj.playerResponse && typeof obj.playerResponse === 'object') {
            cleanPlayerObject(obj.playerResponse);
        }
    }

    let initialPlayerResponseValue = window.ytInitialPlayerResponse;
    if (initialPlayerResponseValue) {
        cleanAdProperties(initialPlayerResponseValue);
    }
    try {
        Object.defineProperty(window, 'ytInitialPlayerResponse', {
            get: function () { return initialPlayerResponseValue; },
            set: function (val) {
                cleanAdProperties(val);
                initialPlayerResponseValue = val;
            },
            configurable: true
        });
    } catch (e) { }

    // Cloak patched browser APIs to preserve native toString signatures
    const originalFunctionToString = Function.prototype.toString;
    const cloakedFunctions = new WeakSet();

    function cloak(fn, original) {
        if (typeof fn === 'function') {
            cloakedFunctions.add(fn);
            if (original && original.name) {
                try {
                    Object.defineProperty(fn, 'name', { value: original.name, configurable: true });
                } catch (e) { }
            }
        }
        return fn;
    }

    try {
        Function.prototype.toString = function () {
            if (cloakedFunctions.has(this)) {
                return 'function ' + (this.name || '') + '() { [native code] }';
            }
            return originalFunctionToString.apply(this, arguments);
        };
        cloakedFunctions.add(Function.prototype.toString);
    } catch (e) { }

    try {
        const originalJsonParse = JSON.parse;
        JSON.parse = cloak(function (text) {
            const parsed = originalJsonParse.apply(this, arguments);
            if (typeof text === 'string' && text.length > 160 && (
                text.indexOf('"playabilityStatus"') !== -1 ||
                text.indexOf('"adPlacements"') !== -1 ||
                text.indexOf('"playerAds"') !== -1 ||
                text.indexOf('"adSlots"') !== -1
            )) {
                cleanAdProperties(parsed);
            }
            return parsed;
        }, originalJsonParse);
    } catch (e) { }

    try {
        if (window.Response && Response.prototype && Response.prototype.json) {
            const originalResponseJson = Response.prototype.json;
            Response.prototype.json = cloak(function () {
                const respUrl = this.url || '';
                const shouldInspect = respUrl.includes('/youtubei/v1/player') ||
                    respUrl.includes('/youtubei/v1/get_watch') ||
                    respUrl.includes('/youtubei/v1/next') ||
                    respUrl.includes('/youtubei/v1/reel') ||
                    respUrl.includes('/youtubei/v1/browse');
                const p = originalResponseJson.apply(this, arguments);
                if (!shouldInspect) return p;
                return p.then(function (data) {
                    cleanAdProperties(data);
                    return data;
                });
            }, originalResponseJson);
        }
    } catch (e) { }

    try {
        Object.defineProperty(HTMLVideoElement.prototype, 'disablePictureInPicture', {
            get: function () { return false; },
            set: function () { },
            configurable: true
        });
    } catch (e) { }

    let sabrWaitUntilMs = 0;
    let pendingSabrRecoveryTimer = null;

    function clearSabrWaitState() {
        sabrWaitUntilMs = 0;
        if (pendingSabrRecoveryTimer) {
            clearTimeout(pendingSabrRecoveryTimer);
            pendingSabrRecoveryTimer = null;
        }
    }

    function readUmpVarint(buf, offset) {
        if (offset >= buf.length) return null;
        const b0 = buf[offset];
        if (b0 < 128) return { value: b0, next: offset + 1 };
        if (b0 < 192 && offset + 1 < buf.length) {
            return { value: (b0 & 63) + (buf[offset + 1] << 6), next: offset + 2 };
        }
        if (b0 < 224 && offset + 2 < buf.length) {
            return { value: (b0 & 31) + (buf[offset + 1] << 5) + (buf[offset + 2] << 13), next: offset + 3 };
        }
        if (b0 < 240 && offset + 3 < buf.length) {
            return {
                value: (b0 & 15) + (buf[offset + 1] << 4) + (buf[offset + 2] << 12) + (buf[offset + 3] << 20),
                next: offset + 4
            };
        }
        if (offset + 4 < buf.length) {
            return {
                value: buf[offset + 1] + (buf[offset + 2] << 8) + (buf[offset + 3] << 16) + (buf[offset + 4] * 16777216),
                next: offset + 5
            };
        }
        return null;
    }

    function readProtoVarint(buf, start, end) {
        let val = 0;
        let shift = 0;
        let idx = start;
        while (idx < end && shift <= 35) {
            const b = buf[idx++];
            val += (b & 127) * Math.pow(2, shift);
            if (b < 128) return { value: val, next: idx };
            shift += 7;
        }
        return null;
    }

    /**
     * Parses Part 35 (NEXT_REQUEST_POLICY) payload bytes for field 4 (backoffTimeMs).
     */
    function inspectPart35BackoffMs(buf, pStart, pEnd) {
        let fPos = pStart;
        while (fPos < pEnd) {
            const tag = readProtoVarint(buf, fPos, pEnd);
            if (!tag) break;
            const wire = tag.value & 7;
            const fieldNum = tag.value >>> 3;
            if (wire === 0) {
                const num = readProtoVarint(buf, tag.next, pEnd);
                if (!num) break;
                if (fieldNum === 4) return num.value;
                fPos = num.next;
            } else if (wire === 2) {
                const len = readProtoVarint(buf, tag.next, pEnd);
                if (!len) break;
                fPos = len.next + len.value;
            } else if (wire === 5) {
                fPos = tag.next + 4;
            } else if (wire === 1) {
                fPos = tag.next + 8;
            } else {
                break;
            }
        }
        return 0;
    }

    /**
     * Incrementally scans UMP part frames for Part 35 (NEXT_REQUEST_POLICY) field 4 (backoffTimeMs),
     * skipping non-control parts without aborting early on multiplexed control + media chunks.
     */
    function scanUmpPartsIncremental(buf) {
        let pos = 0;
        while (pos < buf.length) {
            const partId = readUmpVarint(buf, pos);
            if (!partId) break;
            const partSize = readUmpVarint(buf, partId.next);
            if (!partSize) break;
            const pStart = partSize.next;
            const pEnd = pStart + partSize.value;
            if (partId.value === 35 && pEnd <= buf.length) {
                const backoff = inspectPart35BackoffMs(buf, pStart, pEnd);
                if (backoff > 0) return { found: true, backoffMs: backoff, nextPos: pEnd, abortLargeMedia: false };
            }
            if (partSize.value > 65536 && partId.value !== 35) {
                return { found: false, backoffMs: 0, nextPos: pos, abortLargeMedia: true };
            }
            if (pEnd > buf.length) break;
            pos = pEnd;
        }
        return { found: false, backoffMs: 0, nextPos: pos, abortLargeMedia: false };
    }

    function applySabrBackoffDecision(backoffMs, capturedWatchUrl) {
        if (!backoffMs || window.location.href !== capturedWatchUrl) return;
        if (backoffMs >= 6000) {
            if (recoveredColdWatchUrl !== capturedWatchUrl &&
                (Date.now() - lastPostAdRecoveryMs >= 8000)) {
                if (pendingSabrRecoveryTimer) {
                    clearTimeout(pendingSabrRecoveryTimer);
                    pendingSabrRecoveryTimer = null;
                }
                pendingSabrRecoveryTimer = setTimeout(function () {
                    pendingSabrRecoveryTimer = null;
                    if (window.location.href !== capturedWatchUrl) return;
                    const v = getPrimaryVideo();
                    if (!v || (v.readyState <= 1 && v.currentTime < 0.15 && !v.ended)) {
                        const p = document.querySelector('#movie_player, .html5-video-player');
                        attemptWatchRecovery(p, capturedWatchUrl, 'cold-watch-stall');
                        reportLayoutState();
                    }
                }, 120);
            }
        } else {
            sabrWaitUntilMs = Math.max(sabrWaitUntilMs, Date.now() + backoffMs + 1600);
        }
    }

    function handleSabrControlResponse(resp, requestUrl) {
        try {
            if (!window.__af_shields_enabled || !resp || !resp.ok || !resp.body || typeof resp.clone !== 'function') return;
            if (!(window.location.pathname || '').startsWith('/watch')) return;
            if (requestUrl.indexOf('googlevideo.com/videoplayback') === -1 || requestUrl.indexOf('sabr=1') === -1) return;
            const ct = (resp.headers && resp.headers.get && resp.headers.get('content-type')) || '';
            if (ct && ct.indexOf('yt-ump') === -1) return;

            const capturedWatchUrl = window.location.href;
            const cloned = resp.clone();
            if (!cloned.body || typeof cloned.body.getReader !== 'function') return;
            const reader = cloned.body.getReader();
            let collected = new Uint8Array(0);
            let totalRead = 0;
            const pump = function () {
                reader.read().then(function (step) {
                    if (step && step.value) {
                        totalRead += step.value.length;
                        if (collected.length + step.value.length > 65536 || totalRead > 131072) {
                            try { reader.cancel(); } catch (e) { }
                            return;
                        }
                        const merged = new Uint8Array(collected.length + step.value.length);
                        merged.set(collected);
                        merged.set(step.value, collected.length);
                        collected = merged;

                        const scan = scanUmpPartsIncremental(collected);
                        if (scan.found) {
                            applySabrBackoffDecision(scan.backoffMs, capturedWatchUrl);
                            try { reader.cancel(); } catch (e) { }
                            return;
                        }
                        if (scan.abortLargeMedia) {
                            try { reader.cancel(); } catch (e) { }
                            return;
                        }
                        if (scan.nextPos > 0) {
                            collected = collected.slice(scan.nextPos);
                        }
                    }
                    if (!step || step.done) {
                        const finalScan = scanUmpPartsIncremental(collected);
                        if (finalScan.found) {
                            applySabrBackoffDecision(finalScan.backoffMs, capturedWatchUrl);
                        }
                        return;
                    }
                    pump();
                }).catch(function () {
                    try { reader.cancel(); } catch (e) { }
                });
            };
            pump();
        } catch (e) { }
    }

    if (window.fetch) {
        const originalFetch = window.fetch;
        window.fetch = cloak(function (input) {
            const url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
            if (window.__af_shields_enabled && url) {
                const lower = url.toLowerCase();
                if (lower.includes('/api/stats/ads') ||
                    lower.includes('/pagead/') ||
                    lower.includes('/ptracking') ||
                    lower.includes('/ytcs/adinteraction') ||
                    lower.includes('/get_midroll_info') ||
                    lower.includes('doubleclick.net') ||
                    lower.includes('googleads') ||
                    (lower.includes('/youtubei/v1/log_event') && (lower.includes('adformat') || lower.includes('ad_type')))) {
                    notifyAdBlocked('Blocked fetch: ' + lower.substring(0, 48), 'youtube.com', 'ADVERTISEMENT');
                    return Promise.resolve(new Response('{}', {
                        status: 200,
                        statusText: 'OK',
                        headers: { 'Content-Type': 'application/json' }
                    }));
                }
            }
            const fetchPromise = originalFetch.apply(this, arguments);
            if (url && url.indexOf('googlevideo.com/videoplayback') !== -1 && url.indexOf('sabr=1') !== -1) {
                fetchPromise.then(function (resp) {
                    handleSabrControlResponse(resp, url);
                }).catch(function () { });
            }
            return fetchPromise;
        }, originalFetch);
    }

    const originalXhrOpen = XMLHttpRequest.prototype.open;
    XMLHttpRequest.prototype.open = cloak(function (method, url) {
        this.__isBlockedAd = false;
        if (window.__af_shields_enabled && url && typeof url === 'string') {
            const lower = url.toLowerCase();
            if (lower.includes('/api/stats/ads') ||
                lower.includes('/pagead/') ||
                lower.includes('/ptracking') ||
                lower.includes('/ytcs/adinteraction') ||
                lower.includes('/get_midroll_info') ||
                lower.includes('doubleclick.net') ||
                lower.includes('googleads')) {
                this.__isBlockedAd = true;
                notifyAdBlocked('Blocked XHR: ' + lower.substring(0, 48), 'youtube.com', 'ADVERTISEMENT');
            }
        }
        return originalXhrOpen.apply(this, arguments);
    }, originalXhrOpen);

    const originalXhrSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.send = cloak(function () {
        if (this.__isBlockedAd && window.__af_shields_enabled) {
            this.abort();
            return;
        }
        return originalXhrSend.apply(this, arguments);
    }, originalXhrSend);

    // Playback, ad skip, and recovery state
    let isMutedByShield = false;
    let wasUserMutedBeforeAd = false;
    let userPreferredPlaybackRate = window.__af_preferred_speed || 1.0;
    let lastBlockedTimestamp = 0;
    let hasAttemptedInitialUnmute = false;
    let lastKnownWatchUrl = '';
    let wasAdShowing = false;
    let adEndedTimestamp = 0;
    let adShowingStartMs = 0;
    let adStuckEndedStartMs = 0;
    let watchZeroStateStartMs = 0;
    let lastKnownContentSec = 0;
    let lastPostAdRecoveryUrl = '';
    let lastPostAdRecoveryMs = 0;
    let postAdRecoveryCount = 0;
    let recoveredColdWatchUrl = '';
    let lastPromoScanMs = 0;
    let adBoostTimer = null;

    function scheduleAdFastTick(active) {
        if (active && !adBoostTimer) {
            adBoostTimer = setInterval(handleVideoAdState, 150);
        } else if (!active && adBoostTimer) {
            clearInterval(adBoostTimer);
            adBoostTimer = null;
        }
    }

    function clearBlackoutCurtainOnAllVideos() {
        try {
            if (document.documentElement) {
                document.documentElement.classList.remove('af-ad-active');
            }
            const videos = document.querySelectorAll('video');
            for (let i = 0; i < videos.length; i++) {
                try {
                    videos[i].style.removeProperty('opacity');
                    videos[i].style.removeProperty('filter');
                } catch (e) { }
            }
        } catch (e) { }
    }

    function resolveContentVideoId(player) {
        try {
            const urlVid = new URLSearchParams(window.location.search).get('v');
            if (urlVid) return urlVid;
        } catch (e) { }
        try {
            if ((window.location.pathname || '').startsWith('/shorts/')) {
                const seg = (window.location.pathname || '').split('/')[2];
                if (seg) return seg;
            }
        } catch (e) { }
        try {
            const vd = player && typeof player.getVideoData === 'function' ? player.getVideoData() : null;
            if (vd && vd.video_id && !vd.isAd) return vd.video_id;
        } catch (e) { }
        return null;
    }

    function parseStartTimeParamSeconds() {
        try {
            const rawT = new URLSearchParams(window.location.search).get('t');
            if (!rawT) return 0;
            const n = parseInt(rawT.replace(/s$/i, ''), 10);
            return isFinite(n) && n > 0 ? n : 0;
        } catch (e) {
            return 0;
        }
    }

    function attemptWatchRecovery(player, watchUrl, reason) {
        try {
            if (!player || typeof player.loadVideoById !== 'function') return false;
            const vid = resolveContentVideoId(player);
            if (!vid) return false;

            const resumeSec = reason === 'cold-watch-stall'
                ? parseStartTimeParamSeconds()
                : (lastKnownContentSec > 2 ? Math.floor(lastKnownContentSec) : parseStartTimeParamSeconds());

            if (reason === 'cold-watch-stall') {
                recoveredColdWatchUrl = watchUrl;
            } else {
                if (lastPostAdRecoveryUrl !== watchUrl) {
                    lastPostAdRecoveryUrl = watchUrl;
                    postAdRecoveryCount = 0;
                }
                postAdRecoveryCount++;
                lastPostAdRecoveryMs = Date.now();
            }

            adEndedTimestamp = 0;
            adShowingStartMs = 0;
            adStuckEndedStartMs = 0;
            watchZeroStateStartMs = 0;
            clearSabrWaitState();
            wasAdShowing = false;
            isMutedByShield = false;
            scheduleAdFastTick(false);
            clearBlackoutCurtainOnAllVideos();
            try {
                const v = getPrimaryVideo();
                if (v) {
                    if (!wasUserMutedBeforeAd) v.muted = false;
                    if (userPreferredPlaybackRate <= 4.0) v.playbackRate = userPreferredPlaybackRate;
                }
            } catch (e) { }
            player.loadVideoById(vid, resumeSec);
            if (typeof player.playVideo === 'function') player.playVideo();
            return true;
        } catch (e) {
            return false;
        }
    }

    function scanAndDismissPromos() {
        const now = Date.now();
        if (now - lastPromoScanMs < 700) return;
        lastPromoScanMs = now;
        if (!window.__af_shields_enabled) return;

        try {
            const btns = document.querySelectorAll('ytm-button-renderer, a[aria-label="Open App" i], button[aria-label="Open App" i]');
            for (let i = 0; i < btns.length; i++) {
                const el = btns[i];
                const label = (el.getAttribute('aria-label') || el.innerText || '').trim().toLowerCase();
                if (label === 'open app' || label === 'open in app') {
                    el.style.setProperty('display', 'none', 'important');
                }
            }
            const dismissButtons = document.querySelectorAll(
                'ytm-mealbar-promo-renderer button[aria-label*="Dismiss"], ' +
                'ytm-upsell-dialog-renderer button[aria-label*="Dismiss"], ' +
                'button.yt-spec-button-shape-next--tonal[aria-label*="No thanks"], ' +
                'form[action*="consent"] button, ' +
                'button[aria-label*="Accept the use of cookies" i], ' +
                'button[aria-label*="Reject all" i], ' +
                'ytd-consent-bump-v2-lightbox button, ' +
                '.ytp-ad-overlay-close-button, ' +
                'button[aria-label="Close ad"]'
            );
            for (let j = 0; j < dismissButtons.length; j++) {
                try { dismissButtons[j].click(); } catch (e) { }
            }
            removeEnforcementModals();
        } catch (e) { }
    }

    function removeEnforcementModals() {
        try {
            const enforcementSelectors = [
                'ytd-enforcement-message-view-model',
                'yt-playability-error-supported-renderers',
                'tp-yt-paper-dialog[opened]',
                'ytd-popup-container tp-yt-paper-dialog',
                '.opened[aria-modal="true"]',
                'ytm-mealbar-promo-renderer'
            ];
            let neutralized = false;
            for (let s = 0; s < enforcementSelectors.length; s++) {
                const els = document.querySelectorAll(enforcementSelectors[s]);
                for (let i = 0; i < els.length; i++) {
                    const el = els[i];
                    const tag = el.tagName ? el.tagName.toLowerCase() : '';
                    if (tag === 'tp-yt-paper-dialog' || tag === 'yt-playability-error-supported-renderers' || el.classList.contains('opened')) {
                        const text = el.innerText || '';
                        const hasEnforcementChild = !!el.querySelector('ytd-enforcement-message-view-model');
                        if (!hasEnforcementChild && !text.includes('Ad blocker') && !text.includes('Terms of Service') && !text.includes('ad format')) {
                            continue;
                        }
                    }
                    el.remove();
                    neutralized = true;
                }
            }
            if (neutralized) {
                const backdrops = document.querySelectorAll('iron-overlay-backdrop');
                for (let b = 0; b < backdrops.length; b++) {
                    backdrops[b].remove();
                }
                notifyAdBlocked('Neutralized anti-adblock prompt', 'm.youtube.com', 'COSMETIC_ELEMENT');
                if (document.body && document.body.style.overflow === 'hidden') document.body.style.overflow = '';
                if (document.documentElement && document.documentElement.style.overflow === 'hidden') document.documentElement.style.overflow = '';
                const video = getPrimaryVideo();
                if (video && video.paused && !video.ended && userWantsPlayback) {
                    video.play().catch(function () { });
                }
            }
        } catch (e) { }
    }

    function handleVideoAdState() {
        updatePageContextClasses();
        scanAndDismissPromos();

        const player = document.querySelector('#movie_player, .html5-video-player');
        const video = getPrimaryVideo();
        if (!video) {
            wasAdShowing = false;
            adShowingStartMs = 0;
            adStuckEndedStartMs = 0;
            clearBlackoutCurtainOnAllVideos();
            scheduleAdFastTick(false);
            reportLayoutState();
            return;
        }

        const currentWatchUrl = window.location.href;
        if (currentWatchUrl !== lastKnownWatchUrl) {
            lastKnownWatchUrl = currentWatchUrl;
            hasAttemptedInitialUnmute = false;
            wasAdShowing = false;
            adEndedTimestamp = 0;
            adShowingStartMs = 0;
            adStuckEndedStartMs = 0;
            watchZeroStateStartMs = 0;
            lastKnownContentSec = 0;
            lastPostAdRecoveryUrl = '';
            lastPostAdRecoveryMs = 0;
            postAdRecoveryCount = 0;
            recoveredColdWatchUrl = '';
            clearSabrWaitState();
            clearBlackoutCurtainOnAllVideos();
        }

        const playerContainer = document.getElementById('player-container-id');
        if (playerContainer && video.videoWidth > 0 && video.videoHeight > 0) {
            playerContainer.classList.toggle('af-vertical-video', video.videoHeight > video.videoWidth);
        }

        if (window.__af_shields_enabled) {
            const nowMs = Date.now();
            const pathname = window.location.pathname || '';
            const isWatchRoute = pathname.startsWith('/watch');
            const isEndedTransition = !!(player && player.classList.contains('ended-mode'));

            const hasAdClass = !!(player && (
                player.classList.contains('ad-showing') ||
                player.classList.contains('ad-interrupting')
            ));
            const adOverlay = document.querySelector('.ytp-ad-player-overlay, .ytp-ad-message-container');
            const hasVisibleAdOverlay = isElementTrulyVisible(adOverlay);
            const skipButton = document.querySelector(
                'button.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, ' +
                '.videoAdUiSkipButton, .ytm-skip-ad-button, .ytp-ad-skip-button-text, ' +
                '.ytp-ad-preview-container button'
            );
            const hasVisibleSkipBtn = isElementTrulyVisible(skipButton);
            const isSkipClickable = !!(skipButton && !skipButton.disabled && skipButton.getAttribute('aria-disabled') !== 'true');
            const isAdShowing = hasAdClass || hasVisibleAdOverlay || hasVisibleSkipBtn;

            scheduleAdFastTick(isAdShowing);

            if (isAdShowing) {
                wasAdShowing = true;
                adEndedTimestamp = 0;
                watchZeroStateStartMs = 0;
                adShowingStartMs = adShowingStartMs || nowMs;
                const adElapsedMs = nowMs - adShowingStartMs;

                if (adElapsedMs < 1400) {
                    document.documentElement.classList.add('af-ad-active');
                    try {
                        video.style.setProperty('opacity', '0', 'important');
                        video.style.setProperty('filter', 'brightness(0)', 'important');
                    } catch (e) { }
                } else {
                    clearBlackoutCurtainOnAllVideos();
                }

                if (!video.muted) {
                    wasUserMutedBeforeAd = false;
                    video.muted = true;
                    isMutedByShield = true;
                } else if (!isMutedByShield) {
                    wasUserMutedBeforeAd = true;
                }

                if (isSkipClickable) {
                    try { skipButton.click(); } catch (e) { }
                }

                const isStalledDuringAd = (video.paused || video.readyState <= 1) && adElapsedMs >= 650;
                const canPostAdRecover = (lastPostAdRecoveryUrl !== currentWatchUrl) ||
                    (postAdRecoveryCount < 3 && (nowMs - lastPostAdRecoveryMs) >= 8000);
                if (isWatchRoute && canPostAdRecover &&
                    (isStalledDuringAd || adElapsedMs >= 1100 || (hasAdClass && isEndedTransition))) {
                    if (attemptWatchRecovery(player, currentWatchUrl, 'ad-stall-bypass')) {
                        reportLayoutState();
                        return;
                    }
                }

                if (!isEndedTransition && video.readyState >= 3 && !video.paused &&
                    isFinite(video.duration) && video.duration > 0.25 && video.duration < 300) {
                    let bufEnd = 0;
                    try {
                        if (video.buffered && video.buffered.length > 0) {
                            bufEnd = video.buffered.end(video.buffered.length - 1);
                        }
                    } catch (e) { }
                    if (bufEnd >= video.duration - 0.5 && video.currentTime < video.duration - 0.35) {
                        video.currentTime = video.duration - 0.15;
                    }
                    if (video.playbackRate < 16.0) video.playbackRate = 16.0;
                }

                if (nowMs - lastBlockedTimestamp > 2000) {
                    lastBlockedTimestamp = nowMs;
                    notifyAdBlocked('Skipped video ad slot', 'm.youtube.com', 'ADVERTISEMENT');
                }
            } else {
                adShowingStartMs = 0;
                adStuckEndedStartMs = 0;
                clearBlackoutCurtainOnAllVideos();

                if (isMutedByShield) {
                    video.muted = wasUserMutedBeforeAd;
                    isMutedByShield = false;
                }

                if (video.playbackRate > 4.0 && userPreferredPlaybackRate <= 4.0) {
                    video.playbackRate = userPreferredPlaybackRate;
                }

                const outOfBounds = isFinite(video.duration) && video.duration > 1 && video.currentTime > video.duration + 0.5;
                if (outOfBounds || (wasAdShowing && video.readyState === 0 && video.currentTime > 15)) {
                    try {
                        video.currentTime = 0;
                        if (player && typeof player.seekTo === 'function') player.seekTo(0, true);
                    } catch (e) { }
                }
                if (wasAdShowing) {
                    wasAdShowing = false;
                    adEndedTimestamp = nowMs;
                    if (video.paused && !explicitPauseRequested && userWantsPlayback) {
                        video.play().catch(function () { });
                    }
                }

                if (isWatchRoute && video.readyState >= 2 && video.currentTime > 0.5 && isFinite(video.duration) && video.duration > 15) {
                    lastKnownContentSec = video.currentTime;
                }

                if (isWatchRoute && adEndedTimestamp > 0) {
                    if (video.readyState >= 2 && video.currentTime > 0.15) {
                        adEndedTimestamp = 0;
                    } else if (nowMs - adEndedTimestamp >= 1400 &&
                        video.readyState <= 1 &&
                        video.currentTime < 0.2 &&
                        !explicitPauseRequested &&
                        ((lastPostAdRecoveryUrl !== currentWatchUrl) || (postAdRecoveryCount < 3 && (nowMs - lastPostAdRecoveryMs) >= 8000))) {
                        attemptWatchRecovery(player, currentWatchUrl, 'post-ad-stall');
                        reportLayoutState();
                        return;
                    }
                }

                if (isWatchRoute && adEndedTimestamp === 0) {
                    if (video.readyState === 0 && video.currentTime === 0 && !video.ended && !explicitPauseRequested) {
                        watchZeroStateStartMs = watchZeroStateStartMs || nowMs;
                        if (nowMs >= sabrWaitUntilMs &&
                            nowMs - watchZeroStateStartMs >= 5800 &&
                            recoveredColdWatchUrl !== currentWatchUrl) {
                            attemptWatchRecovery(player, currentWatchUrl, 'cold-watch-stall');
                            reportLayoutState();
                            return;
                        }
                    } else if (video.readyState >= 2 || video.currentTime > 0.1) {
                        watchZeroStateStartMs = 0;
                    }
                }

                const isMediaPath = pathname.startsWith('/watch') || pathname.startsWith('/shorts');
                if (isMediaPath && !video.paused && video.muted && !hasAttemptedInitialUnmute && !isMutedByShield) {
                    hasAttemptedInitialUnmute = true;
                    const unmuteBtn = document.querySelector('.ytp-unmute, .ytp-mute-button');
                    if (unmuteBtn) { try { unmuteBtn.click(); } catch (e) { } }
                    video.muted = false;
                }
            }
        } else {
            adShowingStartMs = 0;
            clearBlackoutCurtainOnAllVideos();
            scheduleAdFastTick(false);
            if (isMutedByShield) {
                video.muted = wasUserMutedBeforeAd;
                isMutedByShield = false;
            }
            if (video.playbackRate > 4.0 && userPreferredPlaybackRate <= 4.0) {
                video.playbackRate = userPreferredPlaybackRate;
            }
        }

        reportLayoutState();
    }

    document.addEventListener('ratechange', function (e) {
        if (e.target && e.target.tagName === 'VIDEO') {
            const v = e.target;
            if (wasAdShowing) {
                if (v.playbackRate < 16.0 && v.playbackRate > 0) {
                    try { v.playbackRate = 16.0; } catch (err) { }
                }
            } else if (v.playbackRate !== 16.0 && v.playbackRate > 0) {
                userPreferredPlaybackRate = v.playbackRate;
            }
        }
    }, true);

    window.__af_set_playback_speed = function (speed) {
        const clamped = Math.max(0.25, Math.min(3.0, Number(speed) || 1.0));
        window.__af_preferred_speed = clamped;
        userPreferredPlaybackRate = clamped;
        const v = getPrimaryVideo();
        if (v && !wasAdShowing) v.playbackRate = clamped;
        updateMediaSession(true);
    };

    window.__af_seek_to = function (sec) {
        const v = getPrimaryVideo();
        if (v && isFinite(sec)) {
            const target = Math.max(0, Number(sec));
            try {
                const p = document.getElementById('movie_player');
                if (p && typeof p.seekTo === 'function') p.seekTo(target, true);
            } catch (e) { }
            v.currentTime = target;
            updateMediaSession(true);
        }
    };

    window.__af_seek_relative = function (deltaSec) {
        const v = getPrimaryVideo();
        if (v && isFinite(deltaSec)) {
            const target = Math.max(0, Math.min(v.duration || 999999, v.currentTime + Number(deltaSec)));
            try {
                const p = document.getElementById('movie_player');
                if (p && typeof p.seekTo === 'function') p.seekTo(target, true);
            } catch (e) { }
            v.currentTime = target;
            updateMediaSession(true);
        }
    };

    // Layout, PiP bounds, and bottom nav bar telemetry
    let lastMiniPlayerState = null;
    let lastFullscreenState = null;
    let lastPlayingState = null;
    let lastWatchState = null;
    let lastVerticalState = null;
    let lastShortsState = null;
    let lastControlsVisibleState = null;
    let lastBoundsKey = '';
    let lastBottomNavHeight = -1;

    function reportPlayerBounds(isWatchPage, isShortsPage, isFullscreen) {
        try {
            const pivotBar = document.querySelector('ytm-pivot-bar-renderer');
            let navH = 0;
            if (pivotBar && isElementTrulyVisible(pivotBar)) {
                navH = Math.round(pivotBar.getBoundingClientRect().height || 0);
            }
            if (navH !== lastBottomNavHeight) {
                lastBottomNavHeight = navH;
                sendToNative({ type: 'bottom_nav_height', height: navH });
            }

            const inMini = !!(window.__af_inapp_miniplayer || document.documentElement.classList.contains('af-inapp-miniplayer'));
            const vpW = Math.round(window.innerWidth || 0);
            let key = '0:0:0:0:' + vpW;
            let payload = { type: 'player_bounds', left: 0, top: 0, right: 0, bottom: 0, viewportW: vpW };
            if ((isWatchPage || isShortsPage) && !isFullscreen && !inMini) {
                const pc = document.getElementById('player-container-id') ||
                    document.querySelector('#movie_player, #player') ||
                    getPrimaryVideo();
                if (pc) {
                    const r = pc.getBoundingClientRect();
                    if (r.height > 80 && r.width > 80) {
                        const left = Math.max(0, Math.round(r.left));
                        const top = Math.max(0, Math.round(r.top));
                        const right = Math.max(left, Math.round(r.right));
                        const bottom = Math.max(top, Math.round(r.bottom));
                        key = left + ':' + top + ':' + right + ':' + bottom + ':' + vpW;
                        payload = { type: 'player_bounds', left: left, top: top, right: right, bottom: bottom, viewportW: vpW };
                    }
                }
            }
            if (key !== lastBoundsKey) {
                lastBoundsKey = key;
                sendToNative(payload);
            }
        } catch (e) { }
    }

    function isCurrentlyFullscreen() {
        return !!(document.fullscreenElement ||
            document.webkitFullscreenElement ||
            document.documentElement.classList.contains('af-pseudo-fullscreen'));
    }

    function arePlayerControlsVisible() {
        try {
            const player = document.querySelector('#movie_player, .html5-video-player');
            if (!player) return false;
            if (player.classList.contains('ytp-autohide') || player.classList.contains('ytp-hide-controls')) {
                return false;
            }
            const bottom = player.querySelector('.ytp-chrome-bottom, .player-controls-bottom');
            if (bottom) return isElementTrulyVisible(bottom);
            return false;
        } catch (e) {
            return false;
        }
    }

    function findOpenInPageOverlay() {
        try {
            // 1. Mobile/desktop interactive search input overlay (ignore passive/unfocused inline search inputs)
            const activeEl = document.activeElement;
            const searchSuggest = firstTrulyVisibleElement(
                'ytm-search-suggestions-section, .gstl_50, ytd-searchbox[has-focus], yt-searchbox[has-focus], ' +
                'ytd-autocomplete-suggestions-renderer, .sbsb_a, [role="listbox"].ytSearchboxComponentSuggestionsContainer',
                document, 120, 50
            );
            const searchHeaderActive = firstTrulyVisibleElement(
                'ytm-mobile-topbar-renderer[mode="search"], header.mobile-topbar-header[data-mode="search"]',
                document, 120, 30
            );
            const searchBackBtn = firstTrulyVisibleElement(
                '.searchbox-back-button, ytm-mobile-topbar-renderer[mode="search"] button[aria-label*="Back" i]',
                document, 24, 24
            );
            const searchInput = firstTrulyVisibleElement(
                'input.yt-searchbox-input, input[name="search_query"], ytm-searchbox input, input.searchbox-input',
                document, 100, 16
            );
            const isHashSearching = (window.location.hash || '').indexOf('searching') !== -1;
            const isInputFocused = !!(activeEl && activeEl.tagName === 'INPUT' &&
                (activeEl.name === 'search_query' || activeEl.classList.contains('yt-searchbox-input') ||
                    activeEl.classList.contains('searchbox-input') || !!activeEl.closest('ytm-searchbox, ytd-searchbox, yt-searchbox')));
            if (isHashSearching || !!searchSuggest || isInputFocused || !!searchBackBtn || !!searchHeaderActive) {
                return { kind: 'search', el: searchHeaderActive || searchSuggest || searchBackBtn || (isInputFocused ? activeEl : searchInput) || document.body };
            }

            // 2. Expanded watch engagement panels (Comments, Description, Live Chat, Chapters, Transcript)
            const candidatePanels = document.querySelectorAll(
                'ytm-engagement-panel-section-list-renderer, ytd-engagement-panel-section-list-renderer'
            );
            for (let i = candidatePanels.length - 1; i >= 0; i--) {
                const p = candidatePanels[i];
                if (!isElementTrulyVisible(p)) continue;
                const container = p.querySelector('.engagement-panel-container') || p;
                const cr = container.getBoundingClientRect();
                const isOffscreenBottom = cr.top >= (window.innerHeight - 140);
                if (cr.width >= 180 && cr.height >= 160 && !isOffscreenBottom) {
                    const visClose = firstTrulyVisibleElement(
                        'button[aria-label*="Close" i]:not(.ytWebScrimHiddenButton), button[aria-label*="Dismiss" i]:not(.ytWebScrimHiddenButton), #close-button button, yt-icon-button#close-button',
                        p, 20, 20
                    );
                    if (visClose || p.getAttribute('visibility') === 'ENGAGEMENT_PANEL_VISIBILITY_EXPANDED') {
                        return { kind: 'panel', el: p };
                    }
                }
            }

            // 3. Genuine modal dialogs & bottom sheets (ignore Shorts feed HUD)
            const strictModalSelectors = [
                'tp-yt-paper-dialog[opened]',
                'dialog[open]',
                '[role="dialog"][aria-modal="true"]',
                'ytm-dialog[open]',
                'tp-yt-iron-dropdown:not([aria-hidden="true"])'
            ];
            const sheetSelectors = isShortsLocation() ? strictModalSelectors : strictModalSelectors.concat([
                '.ytm-bottom-sheet-layout',
                'yt-sheet-view-model',
                'ytm-bottom-sheet-renderer'
            ]);
            const modals = document.querySelectorAll(sheetSelectors.join(', '));
            for (let i = modals.length - 1; i >= 0; i--) {
                const m = modals[i];
                if (m.closest && m.closest('ytm-shorts-player, ytm-reel-video-renderer, reel-video-in-sequence, ytd-reel-video-renderer, ytd-shorts')) continue;
                if (isElementTrulyVisible(m)) {
                    const r = m.getBoundingClientRect();
                    if (r.width >= 180 && r.height >= 100) {
                        return { kind: 'modal', el: m };
                    }
                }
            }

            // 4. YouTube Mobile bottom-sheet-container (host rect may be 0x0 with positioned inner header/items)
            const bsContainers = document.querySelectorAll('bottom-sheet-container[role="dialog"][aria-modal="true"]:not([hidden])');
            for (let i = bsContainers.length - 1; i >= 0; i--) {
                const bs = bsContainers[i];
                const bsStyle = window.getComputedStyle(bs);
                if (bsStyle.display === 'none' || bsStyle.visibility === 'hidden') continue;
                const innerVisible = firstTrulyVisibleElement(
                    '#bottom-sheet-header, .ytm-bottom-sheet-layout, yt-sheet-view-model, .menu-item-button',
                    bs, 140, 14
                );
                if (innerVisible || (window.location.hash || '').indexOf('bottom-sheet') !== -1) {
                    return { kind: 'modal', el: bs };
                }
            }
        } catch (e) { }
        return null;
    }

    let lastOpenOverlayState = null;

    window.__af_has_open_overlay = function () {
        return !!findOpenInPageOverlay();
    };

    window.__af_try_dismiss_overlay = function () {
        try {
            const ov = findOpenInPageOverlay();
            if (!ov) return false;
            let didAct = false;

            if (ov.kind === 'search') {
                const isDesktopHost = !!window.__af_desktop_mode || (window.location.hostname || '').startsWith('www.');
                const backBtn = firstTrulyVisibleElement(
                    'button.mobile-topbar-back-arrow, .searchbox-back-button, ' +
                    'button.overlay-close-button[aria-label*="Close search" i], ' +
                    'ytm-mobile-topbar-renderer button[aria-label*="Back" i]',
                    document, 20, 20
                );
                if (backBtn) {
                    backBtn.click();
                    didAct = true;
                } else {
                    const closeTiny = document.querySelector('button.overlay-close-button[aria-label*="Close search" i]');
                    if (closeTiny) {
                        closeTiny.click();
                        didAct = true;
                    }
                }
                const active = document.activeElement;
                if (active && active.tagName === 'INPUT' && typeof active.blur === 'function') {
                    active.blur();
                    didAct = true;
                }
                if (isDesktopHost && !didAct) {
                    didAct = true;
                    document.body && document.body.click();
                } else if ((window.location.hash || '').indexOf('searching') !== -1 && !didAct) {
                    didAct = true;
                }
            } else if (ov.kind === 'panel') {
                const closeBtn = firstTrulyVisibleElement(
                    'ytm-engagement-panel-title-header-renderer button[aria-label*="Close" i], ' +
                    'button[aria-label*="Close" i]:not(.ytWebScrimHiddenButton), ' +
                    'button[aria-label*="Dismiss" i]:not(.ytWebScrimHiddenButton), ' +
                    '#close-button button, yt-icon-button#close-button, .engagement-panel-close-button',
                    ov.el, 20, 20
                );
                if (closeBtn) {
                    closeBtn.click();
                    didAct = true;
                } else {
                    const scrim = ov.el.querySelector('ytw-scrim, button.ytWebScrimHiddenButton') ||
                        document.querySelector('ytw-scrim, button.ytWebScrimHiddenButton');
                    if (scrim) {
                        scrim.click();
                        didAct = true;
                    }
                }
            } else if (ov.kind === 'modal') {
                const closeBtn = firstTrulyVisibleElement(
                    'button[aria-label*="Close" i]:not(.ytWebScrimHiddenButton), button[aria-label*="Cancel" i], button[aria-label*="Dismiss" i]',
                    ov.el, 16, 16
                ) || ov.el.querySelector(
                    'button.close-button, button[aria-label*="Close" i]:not(.ytWebScrimHiddenButton), button.ytWebScrimHiddenButton'
                );
                if (closeBtn) {
                    closeBtn.click();
                    didAct = true;
                } else {
                    const backdrop = document.querySelector(
                        '.ytm-bottom-sheet-overlay-backdrop, .bottom-sheet-backdrop, tp-yt-iron-overlay-backdrop[opened], .dialog-backdrop, ytw-scrim, button.ytWebScrimHiddenButton'
                    );
                    if (backdrop) {
                        backdrop.click();
                        didAct = true;
                    } else if (ov.el.tagName === 'TP-YT-IRON-DROPDOWN') {
                        didAct = true;
                        document.body && document.body.click();
                    }
                }
            }

            if (didAct) {
                try {
                    const escDown = new KeyboardEvent('keydown', {
                        key: 'Escape', code: 'Escape', keyCode: 27, which: 27,
                        bubbles: true, cancelable: true, composed: true
                    });
                    (ov.el || document).dispatchEvent(escDown);
                    document.body && document.body.dispatchEvent(escDown);
                    document.dispatchEvent(escDown);
                    window.dispatchEvent(escDown);
                } catch (e) { }
            }

            setTimeout(reportLayoutState, 80);
            setTimeout(reportLayoutState, 240);
            return didAct;
        } catch (e) {
            return false;
        }
    };

    window.__af_open_search = function () {
        try {
            const root = document.documentElement;
            const existingInput = firstTrulyVisibleElement(
                'input.yt-searchbox-input, input[name="search_query"], ytm-searchbox input, input.searchbox-input',
                document, 100, 16
            );
            if (existingInput) {
                existingInput.focus();
                existingInput.click();
                setTimeout(reportLayoutState, 80);
                return 'opened';
            }
            const btn = firstTrulyVisibleElement(
                'button.topbar-button-search-button, ' +
                'button[aria-label="Search YouTube" i], ' +
                'ytm-mobile-topbar-renderer button[aria-label*="Search" i], ' +
                '.mobile-topbar-header button[aria-label*="Search" i], ' +
                'ytd-masthead #search-icon-legacy, ' +
                'button[aria-label*="Search" i]',
                document, 20, 20
            ) || document.querySelector(
                'ytm-mobile-topbar-renderer button[aria-label*="Search" i], ' +
                'button.topbar-button-search-button'
            );
            if (btn) {
                if (root) root.classList.add('af-search-active');
                btn.click();
                setTimeout(function () {
                    const inp = firstTrulyVisibleElement(
                        'input.yt-searchbox-input, input[name="search_query"], ytm-searchbox input, input.searchbox-input',
                        document, 80, 14
                    );
                    if (inp) {
                        try { inp.focus(); inp.click(); } catch (e) { }
                    }
                    reportLayoutState();
                }, 100);
                return 'opened';
            }
        } catch (e) { }
        return 'need_load';
    };

    function reportLayoutState() {
        const video = getPrimaryVideo();
        const pathname = window.location.pathname || '';
        const isShortsPage = updatePageContextClasses();
        const isWatchPage = pathname.startsWith('/watch') || isShortsPage;

        const miniPlayerEl = document.querySelector('ytm-miniplayer, .ytm-miniplayer, ytd-miniplayer[active]');
        const isMiniPlayer = !!(miniPlayerEl && isElementTrulyVisible(miniPlayerEl));
        const isPlaying = video ? (!video.paused && !video.ended && (isWatchPage || isMiniPlayer)) : false;
        const isFullscreen = isCurrentlyFullscreen();
        const controlsVisible = arePlayerControlsVisible();
        const overlayInfo = findOpenInPageOverlay();
        const hasOpenOverlay = !!overlayInfo;
        if (document.documentElement) {
            document.documentElement.classList.toggle('af-search-active', !!(overlayInfo && overlayInfo.kind === 'search'));
        }
        reportPlayerBounds(isWatchPage, isShortsPage, isFullscreen);

        const videoWidth = video ? video.videoWidth : 0;
        const videoHeight = video ? video.videoHeight : 0;
        const isVertical = isShortsPage || (videoWidth > 0 && videoHeight > 0 && (videoHeight > videoWidth));

        if (isMiniPlayer !== lastMiniPlayerState ||
            isFullscreen !== lastFullscreenState ||
            isPlaying !== lastPlayingState ||
            isWatchPage !== lastWatchState ||
            isVertical !== lastVerticalState ||
            isShortsPage !== lastShortsState ||
            controlsVisible !== lastControlsVisibleState ||
            hasOpenOverlay !== lastOpenOverlayState) {
            lastMiniPlayerState = isMiniPlayer;
            lastFullscreenState = isFullscreen;
            lastPlayingState = isPlaying;
            lastWatchState = isWatchPage;
            lastVerticalState = isVertical;
            lastShortsState = isShortsPage;
            lastControlsVisibleState = controlsVisible;
            lastOpenOverlayState = hasOpenOverlay;

            sendToNative({
                type: 'layout_state',
                isMiniPlayer: isMiniPlayer,
                isFullscreen: isFullscreen,
                isPlaying: isPlaying,
                isWatchPage: isWatchPage,
                isVertical: isVertical,
                isShortsPage: isShortsPage,
                controlsVisible: controlsVisible,
                hasOpenOverlay: hasOpenOverlay
            });
        }
    }

    // Fullscreen & playback continuity
    let userWantsPlayback = false;
    let isFullscreenTransitioning = false;
    let isMiniTransitioning = false;
    let miniTransitionTimer = null;
    let fullscreenTransitionTimer = null;
    let explicitPauseRequested = false;

    function markMiniTransition() {
        isMiniTransitioning = true;
        if (miniTransitionTimer) clearTimeout(miniTransitionTimer);
        miniTransitionTimer = setTimeout(function () { isMiniTransitioning = false; }, 700);
    }

    function markFullscreenTransition() {
        isFullscreenTransitioning = true;
        if (fullscreenTransitionTimer) clearTimeout(fullscreenTransitionTimer);
        fullscreenTransitionTimer = setTimeout(function () { isFullscreenTransitioning = false; }, 1400);

        if (userWantsPlayback) {
            [40, 140, 360].forEach(function (d) {
                setTimeout(function () {
                    const v = getPrimaryVideo();
                    if (v && v.paused && !v.ended && userWantsPlayback) v.play().catch(function () { });
                }, d);
            });
        }
    }

    const originalMediaPause = HTMLMediaElement.prototype.pause;
    HTMLMediaElement.prototype.pause = function () {
        const inPip = !!(window.__af_pip_active || document.documentElement.classList.contains('af-pip-mode'));
        const isRecentPinch = (Date.now() - lastPinchTime < 1500) || isPinching;
        if ((inPip || isFullscreenTransitioning || isMiniTransitioning || isRecentPinch) && userWantsPlayback && !explicitPauseRequested && !this.ended) {
            return;
        }
        return originalMediaPause.apply(this, arguments);
    };

    window.__af_set_inapp_miniplayer = function (active) {
        const isActive = !!active;
        markMiniTransition();
        window.__af_inapp_miniplayer = isActive;
        document.documentElement.classList.toggle('af-inapp-miniplayer', isActive);
        if (document.body) document.body.classList.toggle('af-inapp-miniplayer', isActive);
        const v = getPrimaryVideo();
        if (v && !v.ended && userWantsPlayback && !explicitPauseRequested && v.paused) {
            v.play().catch(function () { });
        }
        reportLayoutState();
        [80, 260].forEach(function (delayMs) {
            setTimeout(function () {
                window.dispatchEvent(new Event('resize'));
                updatePageContextClasses();
                reportLayoutState();
            }, delayMs);
        });
    };

    window.__af_set_pip_mode = function (active) {
        const isActive = !!active;
        window.__af_pip_active = isActive;
        if (document.documentElement) {
            document.documentElement.classList.toggle('af-pip-mode', isActive);
            if (!isActive && !document.fullscreenElement && !document.webkitFullscreenElement) {
                document.documentElement.classList.remove('af-pseudo-fullscreen');
                document.documentElement.classList.remove('af-fullscreen-extended');
            }
        }
        if (document.body) {
            document.body.classList.toggle('af-pip-mode', isActive);
            if (!isActive && !document.fullscreenElement && !document.webkitFullscreenElement) {
                document.body.classList.remove('af-pseudo-fullscreen');
                document.body.classList.remove('af-fullscreen-extended');
            }
        }
        const v = getPrimaryVideo();
        if (isActive && v && !v.ended) {
            if (!v.paused) userWantsPlayback = true;
            else if (userWantsPlayback && !explicitPauseRequested) v.play().catch(function () { });
        }
        if (!isActive) {
            window.__af_repaint_video();
        }
        reportLayoutState();
    };

    window.__af_repaint_video = function () {
        try {
            updatePageContextClasses();
            if (!wasAdShowing) {
                clearBlackoutCurtainOnAllVideos();
            }
            const pc = document.getElementById('player-container-id');
            const v = getPrimaryVideo();
            if (pc) {
                pc.style.transform = 'translateZ(0)';
                void pc.offsetHeight;
                pc.style.removeProperty('transform');
            }
            if (v) {
                void v.offsetWidth;
                if (!v.paused && !v.ended && v.readyState >= 2) {
                    v.style.setProperty('visibility', 'visible');
                }
            }
            window.dispatchEvent(new Event('resize'));
        } catch (e) { }
    };

    window.__af_resume_playback = function () {
        if (!userWantsPlayback) return;
        const v = getPrimaryVideo();
        if (v && v.paused && !v.ended) v.play().catch(function () { });
        const p = document.querySelector('#movie_player');
        if (p && typeof p.playVideo === 'function') { try { p.playVideo(); } catch (e) { } }
    };

    window.__af_explicit_pause = function () {
        explicitPauseRequested = true;
        userWantsPlayback = false;
        try {
            const p = document.querySelector('#movie_player, .html5-video-player');
            if (p && typeof p.pauseVideo === 'function') p.pauseVideo();
        } catch (e) { }
        const v = getPrimaryVideo();
        if (v) originalMediaPause.call(v);
        setTimeout(function () { explicitPauseRequested = false; }, 500);
        reportLayoutState();
        updateMediaSession(true);
    };

    window.__af_explicit_play = function () {
        explicitPauseRequested = false;
        userWantsPlayback = true;
        try {
            const p = document.querySelector('#movie_player, .html5-video-player');
            if (p && typeof p.playVideo === 'function') p.playVideo();
        } catch (e) { }
        const v = getPrimaryVideo();
        if (v) v.play().catch(function () { });
        reportLayoutState();
        updateMediaSession(true);
    };

    document.addEventListener('play', function (e) {
        if (e.target && e.target.tagName === 'VIDEO') {
            explicitPauseRequested = false;
            userWantsPlayback = true;
            if (!wasAdShowing && e.target.playbackRate !== userPreferredPlaybackRate && userPreferredPlaybackRate <= 4.0) {
                try { e.target.playbackRate = userPreferredPlaybackRate; } catch (err) { }
            }
            handleVideoAdState();
            optimizePlaybackQuality();
            updateMediaSession(true);
            loadSponsorSegmentsForVideo(extractCurrentVideoId());
        }
    }, true);

    document.addEventListener('playing', function (e) {
        if (e.target && e.target.tagName === 'VIDEO') {
            explicitPauseRequested = false;
            userWantsPlayback = true;
            if (!wasAdShowing && e.target.playbackRate !== userPreferredPlaybackRate && userPreferredPlaybackRate <= 4.0) {
                try { e.target.playbackRate = userPreferredPlaybackRate; } catch (err) { }
            }
            loadSponsorSegmentsForVideo(extractCurrentVideoId());
        }
    }, true);

    let isPinching = false;
    let lastPinchTime = 0;

    document.addEventListener('pause', function (e) {
        const video = e.target;
        if (!video || video.tagName !== 'VIDEO') return;
        if (video.ended || explicitPauseRequested) {
            userWantsPlayback = false;
            updateMediaSession(true);
            return;
        }
        const inPip = !!(window.__af_pip_active || document.documentElement.classList.contains('af-pip-mode'));
        const isRecentPinch = (Date.now() - lastPinchTime < 2000) || isPinching;
        if ((inPip || isFullscreenTransitioning || isMiniTransitioning || isRecentPinch) && userWantsPlayback) {
            video.play().catch(function () { });
            return;
        }
        userWantsPlayback = false;
        updateMediaSession(true);
    }, true);

    function isFullscreenTriggerElement(el) {
        if (!el) return false;
        return !!(el.closest && el.closest(
            'button.fullscreen-icon, button.ytp-fullscreen-button, [aria-label*="Full screen" i], [aria-label*="Exit full screen" i], .ytm-fullscreen-button, .player-bottom-controls-fullscreen-icon-visible-area'
        ));
    }

    window.__af_trigger_fullscreen = function () {
        markFullscreenTransition();
        document.documentElement.classList.add('af-pseudo-fullscreen');
        if (document.body) document.body.classList.add('af-pseudo-fullscreen');
        reportLayoutState();
        try {
            const player = document.querySelector('#movie_player, .html5-video-player');
            if (player && typeof player.toggleFullscreen === 'function' && !player.isFullscreen()) {
                player.toggleFullscreen();
            }
        } catch (e) { }
        return true;
    };

    let lastFullscreenTriggerTapMs = 0;
    let suppressNextNativeExitNotify = false;

    window.__af_exit_fullscreen = function () {
        suppressNextNativeExitNotify = true;
        markFullscreenTransition();
        if (document.documentElement) {
            document.documentElement.classList.remove('af-pseudo-fullscreen');
            document.documentElement.classList.remove('af-fullscreen-extended');
        }
        if (document.body) {
            document.body.classList.remove('af-pseudo-fullscreen');
            document.body.classList.remove('af-fullscreen-extended');
        }
        try {
            const player = document.querySelector('#movie_player, .html5-video-player');
            if (player && typeof player.isFullscreen === 'function' && player.isFullscreen() &&
                typeof player.toggleFullscreen === 'function' &&
                !(document.fullscreenElement || document.webkitFullscreenElement)) {
                player.toggleFullscreen();
            }
        } catch (e) { }
        if (document.fullscreenElement || document.webkitFullscreenElement) {
            if (document.exitFullscreen) document.exitFullscreen().catch(function () { });
            else if (document.webkitExitFullscreen) document.webkitExitFullscreen().catch(function () { });
        }
        setTimeout(function () { suppressNextNativeExitNotify = false; }, 500);
        window.__af_repaint_video();
        reportLayoutState();
        return true;
    };

    window.__af_set_fullscreen_mode = function (isExtended) {
        document.documentElement.classList.toggle('af-fullscreen-extended', !!isExtended);
        if (document.body) document.body.classList.toggle('af-fullscreen-extended', !!isExtended);
    };

    window.__af_toggle_fullscreen_mode = function () {
        const isNowExtended = !document.documentElement.classList.contains('af-fullscreen-extended');
        window.__af_set_fullscreen_mode(isNowExtended);
        triggerHaptic();
        sendToNative({ type: 'fullscreen_mode', isExtended: isNowExtended });
        return isNowExtended;
    };

    let lastTapTime = 0;
    let lastTapX = 0;

    document.addEventListener('touchend', function (e) {
        const isFs = isCurrentlyFullscreen();
        if (isPinching) {
            isPinching = false;
            lastPinchTime = Date.now();
            initialPinchDistance = 0;
            pinchGestureHandled = false;
            e.preventDefault();
            e.stopPropagation();
            if (userWantsPlayback) {
                const v = getPrimaryVideo();
                if (v && v.paused && !v.ended) v.play().catch(function () { });
            }
            return;
        }
        if (isFullscreenTriggerElement(e.target)) {
            markFullscreenTransition();
            lastFullscreenTriggerTapMs = Date.now();
            if (document.documentElement.classList.contains('af-pseudo-fullscreen') &&
                !(document.fullscreenElement || document.webkitFullscreenElement)) {
                e.preventDefault();
                e.stopPropagation();
                window.__af_exit_fullscreen();
                sendToNative({ type: 'manual_fullscreen_exit' });
                return;
            }
        }
        if (isFs) {
            sendToNative({ type: 'fullscreen_tap' });
            const now = Date.now();
            const touch = e.changedTouches ? e.changedTouches[0] : null;
            const x = touch ? touch.clientX : (window.innerWidth / 2);
            if (now - lastTapTime < 350 && Math.abs(x - lastTapX) < 80) {
                const screenWidth = window.innerWidth;
                const isCenterTap = (x >= screenWidth * 0.35 && x <= screenWidth * 0.65);
                const target = e.target;
                const isInteractive = target && target.closest('button, .ytp-chrome-bottom, .ytp-chrome-top, .player-control-container, [role="slider"]');
                if (isCenterTap && !isInteractive) {
                    window.__af_toggle_fullscreen_mode();
                    lastTapTime = 0;
                    return;
                }
            }
            lastTapTime = now;
            lastTapX = x;
        }
    }, true);

    let initialPinchDistance = 0;
    let pinchGestureHandled = false;

    function getTouchDistance(touches) {
        if (!touches || touches.length < 2) return 0;
        return Math.hypot(touches[0].clientX - touches[1].clientX, touches[0].clientY - touches[1].clientY);
    }

    document.addEventListener('touchstart', function (e) {
        if (!isCurrentlyFullscreen()) return;
        if (e.touches && e.touches.length >= 2) {
            isPinching = true;
            initialPinchDistance = getTouchDistance(e.touches);
            pinchGestureHandled = false;
            e.preventDefault();
            e.stopPropagation();
        }
    }, { passive: false, capture: true });

    document.addEventListener('touchmove', function (e) {
        if (!isCurrentlyFullscreen() || !isPinching || !initialPinchDistance) return;
        if (e.touches && e.touches.length >= 2) {
            e.preventDefault();
            e.stopPropagation();
            if (pinchGestureHandled) return;
            const scaleRatio = getTouchDistance(e.touches) / initialPinchDistance;
            const isCurrentlyExtended = document.documentElement.classList.contains('af-fullscreen-extended');
            if (scaleRatio > 1.12 && !isCurrentlyExtended) {
                window.__af_set_fullscreen_mode(true);
                userWantsPlayback = true;
                const v = getPrimaryVideo();
                if (v && v.paused && !v.ended) v.play().catch(function () { });
                triggerHaptic();
                pinchGestureHandled = true;
                lastPinchTime = Date.now();
                sendToNative({ type: 'fullscreen_mode', isExtended: true });
            } else if (scaleRatio < 0.88 && isCurrentlyExtended) {
                window.__af_set_fullscreen_mode(false);
                userWantsPlayback = true;
                const v = getPrimaryVideo();
                if (v && v.paused && !v.ended) v.play().catch(function () { });
                triggerHaptic();
                pinchGestureHandled = true;
                lastPinchTime = Date.now();
                sendToNative({ type: 'fullscreen_mode', isExtended: false });
            }
        }
    }, { passive: false, capture: true });

    function onFullscreenChangeEvt() {
        const nativeFs = !!(document.fullscreenElement || document.webkitFullscreenElement);
        if (!nativeFs) {
            document.documentElement.classList.remove('af-pseudo-fullscreen');
            document.documentElement.classList.remove('af-fullscreen-extended');
            if (document.body) {
                document.body.classList.remove('af-pseudo-fullscreen');
                document.body.classList.remove('af-fullscreen-extended');
            }
            if (!suppressNextNativeExitNotify && (Date.now() - lastFullscreenTriggerTapMs < 1500)) {
                sendToNative({ type: 'manual_fullscreen_exit' });
            }
        }
        markFullscreenTransition();
        reportLayoutState();
    }
    document.addEventListener('fullscreenchange', onFullscreenChangeEvt, true);
    document.addEventListener('webkitfullscreenchange', onFullscreenChangeEvt, true);

    // Preserve active visibility state for background audio playback
    try {
        Object.defineProperty(document, 'hidden', { get: function () { return false; }, configurable: true });
        Object.defineProperty(document, 'visibilityState', { get: function () { return 'visible'; }, configurable: true });
        Object.defineProperty(document, 'webkitHidden', { get: function () { return false; }, configurable: true });
        Object.defineProperty(document, 'webkitVisibilityState', { get: function () { return 'visible'; }, configurable: true });
        document.hasFocus = function () { return true; };
    } catch (e) { }

    ['visibilitychange', 'webkitvisibilitychange', 'pagehide'].forEach(function (evt) {
        window.addEventListener(evt, function (e) { e.stopImmediatePropagation(); }, true);
        document.addEventListener(evt, function (e) { e.stopImmediatePropagation(); }, true);
    });

    window.__af_set_preferred_quality = function (qualityCode) {
        if (!qualityCode) return;
        window.__af_preferred_quality = qualityCode;
        lastQualityVideoUrl = '';
        optimizePlaybackQuality();
    };

    let lastQualityVideoUrl = '';
    function optimizePlaybackQuality() {
        const player = document.querySelector('#movie_player, .html5-video-player');
        if (!player) return;
        const currentUrl = window.location.href;
        if (currentUrl === lastQualityVideoUrl) return;

        try {
            if (window.__af_preferred_quality === 'auto') {
                lastQualityVideoUrl = currentUrl;
                return;
            }
            if (typeof player.getAvailableQualityLevels === 'function') {
                const levels = player.getAvailableQualityLevels();
                if (levels && levels.length > 0) {
                    let preference = ['hd1080', 'hd2160', 'hd1440', 'hd720', 'large', 'medium'];
                    let minLevel = 'large';
                    if (window.__af_preferred_quality === 'medium') {
                        preference = ['medium', 'small', 'tiny', 'large', 'hd720'];
                        minLevel = 'tiny';
                    } else if (window.__af_preferred_quality === 'hd720') {
                        preference = ['hd720', 'large', 'medium', 'hd1080'];
                        minLevel = 'medium';
                    }

                    let chosen = null;
                    for (let i = 0; i < preference.length; i++) {
                        if (levels.includes(preference[i])) { chosen = preference[i]; break; }
                    }
                    if (!chosen) chosen = levels[0];
                    if (chosen) {
                        const effectiveMin = levels.includes(minLevel) ? minLevel : chosen;
                        if (typeof player.setPlaybackQualityRange === 'function') {
                            player.setPlaybackQualityRange(effectiveMin, chosen);
                        }
                        if (typeof player.setPlaybackQuality === 'function') {
                            player.setPlaybackQuality(chosen);
                        }
                        lastQualityVideoUrl = currentUrl;
                    }
                }
            }
        } catch (e) { }
    }

    // Native Media3 bridge state reporting
    let lastReportedPlayState = null;
    let lastReportedVideoId = '';
    let lastReportedSec = 0;
    let sessionEverPlayed = false;

    function updateMediaSession(force) {
        const video = getPrimaryVideo();
        const pathname = window.location.pathname || '';
        const isShorts = isShortsLocation();
        const isWatch = pathname.startsWith('/watch') || isShorts;
        const miniPlayerEl = document.querySelector('ytm-miniplayer, .ytm-miniplayer, ytd-miniplayer[active]');
        const isMiniPlayer = !!(miniPlayerEl && isElementTrulyVisible(miniPlayerEl));
        const inMediaContext = isWatch || isMiniPlayer;

        if (!video || !inMediaContext) {
            if (sessionEverPlayed && !inMediaContext) {
                sessionEverPlayed = false;
                lastReportedPlayState = null;
                lastReportedVideoId = '';
                sendToNative({ type: 'media_inactive' });
            }
            return;
        }

        const isPlaying = !video.paused && !video.ended;
        if (isPlaying) sessionEverPlayed = true;
        if (!sessionEverPlayed) return;

        try {
            const videoId = extractCurrentVideoId();
            const currentSec = Math.floor(video.currentTime || 0);
            if (!force &&
                isPlaying === lastReportedPlayState &&
                videoId === lastReportedVideoId &&
                Math.abs(currentSec - lastReportedSec) < 2) {
                return;
            }
            lastReportedPlayState = isPlaying;
            lastReportedVideoId = videoId;
            lastReportedSec = currentSec;

            const titleEl = document.querySelector(
                'h2.slim-video-information-title, .slim-video-information-title, ytm-slim-video-information-renderer h2, ' +
                '.slim-video-metadata-title, ytm-video-description-header-renderer h2, h1.title, .watch-title, ytm-watch .title'
            );
            let title = titleEl ? titleEl.innerText.trim() : '';
            if (!title || title.toLowerCase() === 'youtube') {
                try {
                    const mp = document.querySelector('#movie_player, .html5-video-player');
                    const vd = mp && typeof mp.getVideoData === 'function' ? mp.getVideoData() : null;
                    if (vd && vd.title) title = String(vd.title).trim();
                } catch (e) { }
            }
            if ((!title || title.toLowerCase() === 'youtube') && document.title) {
                const dt = document.title.replace(/ - YouTube$/i, '').trim();
                if (dt && dt.toLowerCase() !== 'youtube') title = dt;
            }

            const authorEl = document.querySelector(
                'ytm-slim-owner-renderer .slim-owner-channel-name, ytm-video-owner-renderer .slim-owner-channel-name, ' +
                '.slim-owner-channel-name, ytm-slim-owner-renderer .slim-owner-bylines-container .yt-core-attributed-string, ' +
                'ytm-slim-owner-renderer a[href*="/channel/"], ytm-slim-owner-renderer a[href*="/@"], ' +
                'ytm-slim-owner-renderer a[href*="/c/"], #owner-name, ytm-channel-thumbnail-with-link-renderer .yt-core-attributed-string'
            );
            let rawAuthor = authorEl ? authorEl.innerText.trim().split('\n')[0].trim() : '';
            if (!rawAuthor) {
                try {
                    const mp = document.querySelector('#movie_player, .html5-video-player');
                    const vd = mp && typeof mp.getVideoData === 'function' ? mp.getVideoData() : null;
                    if (vd && vd.author) rawAuthor = String(vd.author).trim();
                } catch (e) { }
            }
            const duration = isFinite(video.duration) ? video.duration : 0;

            sendToNative({
                type: 'media_state',
                videoId: videoId,
                title: title,
                author: rawAuthor || 'YouTube',
                videoUrl: window.location.href,
                isPlaying: isPlaying,
                positionSec: video.currentTime || 0,
                durationSec: duration,
                playbackRate: wasAdShowing ? userPreferredPlaybackRate : (video.playbackRate || 1.0)
            });
        } catch (e) { }
    }

    // SponsorBlock segment loader and auto-skip (Trusted-Types safe)
    window.__af_set_sponsorblock_enabled = function (enabled) {
        window.__af_sponsorblock_enabled = !!enabled;
        if (enabled) {
            currentSponsorVideoId = '';
            loadSponsorSegmentsForVideo(extractCurrentVideoId());
        } else {
            currentSponsorSegments = [];
        }
    };

    let currentSponsorVideoId = '';
    let currentSponsorSegments = [];
    let lastSkippedSegmentUuid = '';

    function showSponsorBlockHUD(message) {
        try {
            let hud = document.getElementById('af-sponsor-hud');
            if (!hud) {
                hud = document.createElement('div');
                hud.id = 'af-sponsor-hud';
                hud.style.cssText = `
                    position: fixed !important;
                    top: 60px !important;
                    left: 50% !important;
                    transform: translateX(-50%) !important;
                    background: rgba(14, 14, 18, 0.92) !important;
                    backdrop-filter: blur(12px) !important;
                    -webkit-backdrop-filter: blur(12px) !important;
                    color: #F5F5F7 !important;
                    padding: 7px 14px !important;
                    border-radius: 20px !important;
                    font-family: -apple-system, Roboto, sans-serif !important;
                    font-size: 12px !important;
                    font-weight: 600 !important;
                    border: 1px solid rgba(48, 209, 88, 0.42) !important;
                    box-shadow: 0 6px 20px rgba(0, 0, 0, 0.48) !important;
                    z-index: 2147483647 !important;
                    pointer-events: none !important;
                    display: flex !important;
                    align-items: center !important;
                    gap: 6px !important;
                    transition: opacity 0.25s ease, transform 0.25s ease !important;
                    opacity: 0 !important;
                `;
                (document.body || document.documentElement).appendChild(hud);
            }
            hud.textContent = '';
            const dot = document.createElement('span');
            dot.style.cssText = 'width:6px;height:6px;border-radius:50%;background:#30D158;display:inline-block;';
            const msgSpan = document.createElement('span');
            msgSpan.textContent = message;
            hud.appendChild(dot);
            hud.appendChild(msgSpan);

            hud.style.opacity = '1';
            hud.style.transform = 'translateX(-50%) translateY(0)';
            if (hud._fadeTimer) clearTimeout(hud._fadeTimer);
            hud._fadeTimer = setTimeout(function () {
                hud.style.opacity = '0';
                hud.style.transform = 'translateX(-50%) translateY(-6px)';
            }, 2200);
        } catch (e) { }
    }

    function extractCurrentVideoId() {
        try {
            const url = new URL(window.location.href);
            if (url.searchParams.has('v')) return url.searchParams.get('v') || '';
            if (url.pathname.startsWith('/shorts/')) {
                return (url.pathname.split('/shorts/')[1] || '').split('/')[0].split('?')[0];
            }
            const player = document.querySelector('#movie_player');
            if (player && typeof player.getVideoData === 'function') {
                const data = player.getVideoData();
                if (data && data.video_id) return data.video_id;
            }
        } catch (e) { }
        return '';
    }

    function loadSponsorSegmentsForVideo(videoId) {
        if (!videoId || videoId === currentSponsorVideoId) return;
        currentSponsorVideoId = videoId;
        currentSponsorSegments = [];
        lastSkippedSegmentUuid = '';
        if (!window.__af_sponsorblock_enabled) return;

        const categories = encodeURIComponent(JSON.stringify(['sponsor', 'selfpromo', 'interaction', 'intro', 'outro']));
        const apiUrl = 'https://sponsor.ajay.app/api/skipSegments?videoID=' + encodeURIComponent(videoId) + '&categories=' + categories;

        fetch(apiUrl, { method: 'GET', mode: 'cors' })
            .then(function (res) { return res.status === 200 ? res.json() : []; })
            .then(function (segments) {
                if (Array.isArray(segments) && segments.length > 0 && currentSponsorVideoId === videoId) {
                    currentSponsorSegments = segments.map(function (s) {
                        return {
                            uuid: s.UUID || (s.segment[0] + '-' + s.segment[1]),
                            start: s.segment[0],
                            end: s.segment[1],
                            category: s.category || 'sponsor'
                        };
                    }).sort(function (a, b) { return a.start - b.start; });
                }
            })
            .catch(function () { });
    }

    function checkAndSkipSponsorSegments() {
        if (!window.__af_sponsorblock_enabled || currentSponsorSegments.length === 0) return;
        const video = getPrimaryVideo();
        if (!video || video.paused || video.ended) return;

        const curTime = video.currentTime;
        for (let i = 0; i < currentSponsorSegments.length; i++) {
            const seg = currentSponsorSegments[i];
            if (curTime >= seg.start - 0.25 && curTime < seg.end - 0.25) {
                if (lastSkippedSegmentUuid !== seg.uuid) {
                    lastSkippedSegmentUuid = seg.uuid;
                    video.currentTime = seg.end;
                    triggerHaptic();
                    const duration = Math.max(1, Math.round(seg.end - seg.start));
                    const catLabel = seg.category === 'sponsor' ? 'Sponsor' : (seg.category === 'selfpromo' ? 'Self-Promo' : 'Segment');
                    showSponsorBlockHUD('Skipped ' + catLabel + ' (' + duration + 's)');
                    sendToNative({
                        type: 'sponsor_skipped',
                        category: seg.category,
                        durationSec: seg.end - seg.start
                    });
                }
                break;
            }
        }
    }

    // Single coalesced MutationObserver instead of redundant DOM observers + 250ms poll
    let scheduledRaf = 0;
    let scheduledTrailingTimer = 0;
    let lastMutationCheckMs = 0;

    function scheduleStateRefresh(immediate) {
        if (immediate) {
            if (scheduledRaf) {
                cancelAnimationFrame(scheduledRaf);
                scheduledRaf = 0;
            }
            if (scheduledTrailingTimer) {
                clearTimeout(scheduledTrailingTimer);
                scheduledTrailingTimer = 0;
            }
            lastMutationCheckMs = Date.now();
            handleVideoAdState();
            return;
        }
        if (scheduledRaf) return;
        const now = Date.now();
        const remaining = 140 - (now - lastMutationCheckMs);
        if (remaining > 0) {
            if (!scheduledTrailingTimer) {
                scheduledTrailingTimer = setTimeout(function () {
                    scheduledTrailingTimer = 0;
                    scheduleStateRefresh(false);
                }, remaining + 16);
            }
            return;
        }
        scheduledRaf = window.requestAnimationFrame(function () {
            scheduledRaf = 0;
            lastMutationCheckMs = Date.now();
            handleVideoAdState();
        });
    }

    const observer = new MutationObserver(function (mutations) {
        for (let i = 0; i < mutations.length; i++) {
            const m = mutations[i];
            if (m.type === 'attributes' && m.attributeName === 'class') {
                const cl = m.target && m.target.classList;
                if (cl && (cl.contains('ad-showing') || cl.contains('ad-interrupting') ||
                    cl.contains('ytp-autohide') || cl.contains('ytp-hide-controls'))) {
                    scheduleStateRefresh(true);
                    return;
                }
            } else if (m.type === 'childList' && m.addedNodes && m.addedNodes.length > 0) {
                for (let n = 0; n < m.addedNodes.length; n++) {
                    const tag = m.addedNodes[n].tagName;
                    if (tag === 'VIDEO' || tag === 'YTM-AD-SLOT-RENDERER' || tag === 'YTD-AD-SLOT-RENDERER') {
                        scheduleStateRefresh(true);
                        return;
                    }
                }
            }
        }
        scheduleStateRefresh(false);
    });

    function startObserving() {
        const root = document.body || document.documentElement;
        if (root) {
            try {
                observer.disconnect();
                observer.observe(root, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['class', 'open', 'opened', 'hidden', 'aria-hidden', 'aria-modal', 'has-focus', 'mode', 'data-mode', 'visibility', 'style']
                });
            } catch (e) { }
            applyCurrentTheme();
            handleVideoAdState();
        } else {
            setTimeout(startObserving, 80);
        }
    }
    startObserving();
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', function () {
            updatePageContextClasses();
            applyCurrentTheme();
            startObserving();
        }, { once: true });
    }

    ['focusin', 'focusout'].forEach(function (evt) {
        document.addEventListener(evt, function () {
            scheduleStateRefresh(false);
        }, true);
    });

    window.__af_reinit_shields = function () {
        userPreferredPlaybackRate = window.__af_preferred_speed || 1.0;
        if (window.__af_inapp_miniplayer !== undefined) {
            document.documentElement.classList.toggle('af-inapp-miniplayer', !!window.__af_inapp_miniplayer);
            if (document.body) document.body.classList.toggle('af-inapp-miniplayer', !!window.__af_inapp_miniplayer);
        }
        updatePageContextClasses();
        applyCurrentTheme();
        handleVideoAdState();
        const v = getPrimaryVideo();
        if (v && !wasAdShowing && v.playbackRate !== userPreferredPlaybackRate && userPreferredPlaybackRate <= 4.0) {
            try { v.playbackRate = userPreferredPlaybackRate; } catch (e) { }
        }
        optimizePlaybackQuality();
        updateMediaSession(true);
        loadSponsorSegmentsForVideo(extractCurrentVideoId());
    };

    function onNavigationTransition() {
        const wasShorts = !!(document.documentElement && document.documentElement.classList.contains('af-shorts-page'));
        const nowShorts = updatePageContextClasses();
        applyCurrentTheme();
        handleVideoAdState();
        setTimeout(function () {
            const updatedShorts = updatePageContextClasses();
            if ((!wasShorts && (nowShorts || updatedShorts)) || (wasShorts && !updatedShorts)) {
                window.dispatchEvent(new Event('resize'));
            }
            handleVideoAdState();
        }, 90);
    }

    ['pushState', 'replaceState'].forEach(function (method) {
        try {
            const orig = history[method];
            if (typeof orig === 'function') {
                history[method] = function () {
                    const res = orig.apply(this, arguments);
                    onNavigationTransition();
                    return res;
                };
            }
        } catch (e) { }
    });

    ['yt-navigate-start', 'yt-navigate-finish', 'yt-page-data-updated', 'spfdone', 'popstate', 'hashchange'].forEach(function (evt) {
        window.addEventListener(evt, function () {
            onNavigationTransition();
            loadSponsorSegmentsForVideo(extractCurrentVideoId());
            setTimeout(handleVideoAdState, 120);
            setTimeout(function () {
                handleVideoAdState();
                optimizePlaybackQuality();
                updateMediaSession(true);
                loadSponsorSegmentsForVideo(extractCurrentVideoId());
            }, 480);
        });
    });

    ['playing', 'play', 'waiting', 'seeking', 'seeked', 'loadstart', 'loadeddata', 'canplay', 'ended'].forEach(function (evt) {
        document.addEventListener(evt, function (e) {
            if (e.target && e.target.tagName === 'VIDEO') {
                handleVideoAdState();
                updateMediaSession(evt === 'play' || evt === 'playing' || evt === 'seeked' || evt === 'ended');
            }
        }, true);
    });

    let lastTimeUpdateMs = 0;
    document.addEventListener('timeupdate', function (e) {
        if (!e.target || e.target.tagName !== 'VIDEO') return;
        const now = Date.now();
        if (wasAdShowing || now - lastTimeUpdateMs >= 450) {
            lastTimeUpdateMs = now;
            checkAndSkipSponsorSegments();
            if (wasAdShowing) handleVideoAdState();
            else updateMediaSession(false);
        }
    }, true);

    document.addEventListener('click', function (e) {
        const a = e.target && e.target.closest ? e.target.closest('a') : null;
        if (a && a.href && a.href.startsWith('vnd.youtube:')) {
            e.preventDefault();
            e.stopPropagation();
            const host = window.__af_desktop_mode ? 'www.youtube.com' : 'm.youtube.com';
            const clean = a.href.replace(/^vnd\.youtube:\/{0,2}/i, '').replace(/^\//, '');
            const target = clean.startsWith('watch') || clean.startsWith('shorts') || clean.startsWith('@') || clean.startsWith('channel')
                ? ('https://' + host + '/' + clean)
                : ('https://' + host + '/watch?v=' + clean);
            window.location.href = target;
        }
    }, true);

    // Lightweight watch-only maintenance heartbeat (idle on non-video feeds)
    setInterval(function () {
        const path = window.location.pathname || '';
        if (path.startsWith('/watch') || path.startsWith('/shorts') || window.__af_inapp_miniplayer) {
            handleVideoAdState();
            checkAndSkipSponsorSegments();
            updateMediaSession(false);
        }
    }, 1000);

})();
