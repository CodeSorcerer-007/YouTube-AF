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

    function isShortsLocation() {
        const pathname = window.location.pathname || '';
        return pathname.startsWith('/shorts') ||
            !!(document.body && (
                document.body.classList.contains('page-shorts') ||
                document.body.classList.contains('shorts-carousel')
            )) ||
            !!document.querySelector('ytm-shorts-player, ytm-reel-video-renderer, reel-video-in-sequence, .reel-player-overlay-main-content');
    }

    function updatePageContextClasses() {
        try {
            const isShorts = isShortsLocation();
            document.documentElement.classList.toggle('af-shorts-page', isShorts);
            const pathname = window.location.pathname || '';
            document.documentElement.classList.toggle('af-watch-page', pathname.startsWith('/watch') && !isShorts);
            return isShorts;
        } catch (e) {
            return false;
        }
    }
    updatePageContextClasses();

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
            ensureDesktopViewport();
            const themeName = window.__af_current_theme || 'OLED_DARK';
            const isLight = themeName === 'LIGHT';
            const isStandardDark = themeName === 'DARK';
            const bgColor = isLight ? '#FFFFFF' : (isStandardDark ? '#0F0F11' : '#000000');

            if (isLight) {
                if (document.documentElement.hasAttribute('dark')) {
                    document.documentElement.removeAttribute('dark');
                }
                document.documentElement.style.colorScheme = 'light';
                if (document.body && document.body.style.backgroundColor !== 'rgb(255, 255, 255)') {
                    document.body.style.backgroundColor = '#FFFFFF';
                }
            } else {
                if (document.documentElement.getAttribute('dark') !== 'true') {
                    document.documentElement.setAttribute('dark', 'true');
                }
                document.documentElement.style.colorScheme = 'dark';
                if (document.body && document.body.style.backgroundColor !== bgColor) {
                    document.body.style.backgroundColor = bgColor;
                }
            }

            const headOrRoot = document.head || document.documentElement;
            if (!headOrRoot) return;

            let style = document.getElementById('af-style-fixes');
            if (!style) {
                style = document.createElement('style');
                style.id = 'af-style-fixes';
                headOrRoot.appendChild(style);
            }

            const shieldsKey = window.__af_shields_enabled ? '1' : '0';
            const cosmeticKey = window.__af_cosmetic_enabled ? '1' : '0';
            const applyKey = themeName + '_' + bgColor + '_' + shieldsKey + '_' + cosmeticKey;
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
                html.af-pseudo-fullscreen ytm-single-column-watch-next-results-renderer > :not(#player-container-id) {
                    display: none !important;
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
                html.af-fullscreen-extended #movie_player {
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
    applyCurrentTheme();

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

            // Keep server-side DAI/SABR manifests intact so streams do not deadlock at 0:00
            const isServerDaiOrSabr = !!(
                (obj.streamingData && obj.streamingData.serverAbrStreamingUrl) ||
                obj.adBreakHeartbeatParams
            );
            if (isServerDaiOrSabr) return;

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

    if (window.fetch) {
        const originalFetch = window.fetch;
        window.fetch = cloak(function (input) {
            if (window.__af_shields_enabled) {
                const url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                if (url) {
                    const lower = url.toLowerCase();
                    if (lower.includes('/api/stats/ads') ||
                        lower.includes('/pagead/') ||
                        lower.includes('/ptracking') ||
                        lower.includes('doubleclick.net') ||
                        lower.includes('googleads') ||
                        (lower.includes('/youtubei/v1/log_event') && (lower.includes('adformat') || lower.includes('ad_type')))) {
                        notifyAdBlocked('Blocked fetch: ' + lower.substring(0, 48), 'youtube.com', 'ADVERTISEMENT');
                        return Promise.resolve(new Response('', { status: 200, statusText: 'OK' }));
                    }
                }
            }
            return originalFetch.apply(this, arguments);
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
    let adStuckEndedStartMs = 0;
    let watchZeroStateStartMs = 0;
    let recoveredPostAdUrl = '';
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

    function attemptWatchRecovery(player, watchUrl, reason) {
        try {
            if (!player || typeof player.loadVideoById !== 'function') return false;
            let vid = null;
            try {
                const vd = typeof player.getVideoData === 'function' ? player.getVideoData() : null;
                if (vd && vd.video_id) vid = vd.video_id;
            } catch (e) { }
            if (!vid) {
                try { vid = new URLSearchParams(window.location.search).get('v'); } catch (e) { }
            }
            if (!vid) return false;

            if (reason === 'cold-watch-stall') recoveredColdWatchUrl = watchUrl;
            else recoveredPostAdUrl = watchUrl;

            adEndedTimestamp = 0;
            adStuckEndedStartMs = 0;
            watchZeroStateStartMs = 0;
            wasAdShowing = false;
            isMutedByShield = false;
            scheduleAdFastTick(false);
            try {
                const v = getPrimaryVideo();
                if (v && !wasUserMutedBeforeAd) v.muted = false;
            } catch (e) { }
            player.loadVideoById(vid, 0);
            if (typeof player.playVideo === 'function') player.playVideo();
            return true;
        } catch (e) {
            return false;
        }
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
                'iron-overlay-backdrop',
                '.opened[aria-modal="true"]',
                'ytm-mealbar-promo-renderer'
            ];
            let neutralized = false;
            for (let s = 0; s < enforcementSelectors.length; s++) {
                const els = document.querySelectorAll(enforcementSelectors[s]);
                for (let i = 0; i < els.length; i++) {
                    const el = els[i];
                    if (el.tagName && el.tagName.toLowerCase() === 'tp-yt-paper-dialog') {
                        const text = el.innerText || '';
                        if (!text.includes('Ad blocker') && !text.includes('Terms of Service') && !text.includes('ad format')) {
                            continue;
                        }
                    }
                    el.remove();
                    neutralized = true;
                }
            }
            if (neutralized) {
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
            adStuckEndedStartMs = 0;
            watchZeroStateStartMs = 0;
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

            const hasAdClass = player && (
                player.classList.contains('ad-showing') ||
                player.classList.contains('ad-interrupting')
            );
            const adOverlay = document.querySelector('.ytp-ad-player-overlay, .ytp-ad-message-container');
            const hasVisibleAdOverlay = isElementTrulyVisible(adOverlay);
            const skipButton = document.querySelector(
                'button.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, .videoAdUiSkipButton, ' +
                '.ytm-skip-ad-button, .ytp-ad-skip-button-text, .ytp-ad-preview-container button, ' +
                'button[class*="skip-button"]'
            );
            const hasVisibleSkipBtn = isElementTrulyVisible(skipButton);
            const isSkipClickable = !!(skipButton && !skipButton.disabled && skipButton.getAttribute('aria-disabled') !== 'true');
            const isAdShowing = hasAdClass || hasVisibleAdOverlay || hasVisibleSkipBtn;

            scheduleAdFastTick(isAdShowing);

            if (isAdShowing) {
                wasAdShowing = true;
                adEndedTimestamp = 0;
                watchZeroStateStartMs = 0;
                document.documentElement.classList.add('af-ad-active');
                try {
                    video.style.setProperty('opacity', '0', 'important');
                    video.style.setProperty('filter', 'brightness(0)', 'important');
                } catch (e) { }

                if (!video.muted) {
                    wasUserMutedBeforeAd = false;
                    video.muted = true;
                    isMutedByShield = true;
                } else if (!isMutedByShield) {
                    wasUserMutedBeforeAd = true;
                }

                if (isWatchRoute && hasAdClass && isEndedTransition && video.readyState === 0) {
                    adStuckEndedStartMs = adStuckEndedStartMs || nowMs;
                    if (nowMs - adStuckEndedStartMs >= 1200 && recoveredPostAdUrl !== currentWatchUrl) {
                        attemptWatchRecovery(player, currentWatchUrl, 'ad-ended-stall');
                        reportLayoutState();
                        return;
                    }
                } else {
                    adStuckEndedStartMs = 0;
                }

                if (!isEndedTransition && video.readyState >= 2 && isFinite(video.duration) && video.duration > 0.25 && video.duration < 300) {
                    let bufEnd = 0;
                    try {
                        if (video.buffered && video.buffered.length > 0) {
                            bufEnd = video.buffered.end(video.buffered.length - 1);
                        }
                    } catch (e) { }
                    if (video.readyState >= 3 && bufEnd > video.currentTime + 0.3) {
                        const safeTarget = Math.min(video.duration - 0.15, bufEnd - 0.08);
                        if (safeTarget > video.currentTime + 0.25) video.currentTime = safeTarget;
                    }
                    if (video.playbackRate < 16.0) video.playbackRate = 16.0;
                }

                if (isSkipClickable) {
                    try { skipButton.click(); } catch (e) { }
                }

                if (nowMs - lastBlockedTimestamp > 2000) {
                    lastBlockedTimestamp = nowMs;
                    notifyAdBlocked('Skipped video ad slot', 'm.youtube.com', 'ADVERTISEMENT');
                }
            } else {
                adStuckEndedStartMs = 0;
                document.documentElement.classList.remove('af-ad-active');
                try {
                    video.style.removeProperty('opacity');
                    video.style.removeProperty('filter');
                } catch (e) { }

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

                if (isWatchRoute && adEndedTimestamp > 0) {
                    if (video.readyState >= 2 && video.currentTime > 0.15) {
                        adEndedTimestamp = 0;
                    } else if (nowMs - adEndedTimestamp >= 2200 &&
                        video.readyState <= 1 &&
                        video.currentTime < 0.2 &&
                        !explicitPauseRequested &&
                        recoveredPostAdUrl !== currentWatchUrl) {
                        attemptWatchRecovery(player, currentWatchUrl, 'post-ad-stall');
                        reportLayoutState();
                        return;
                    }
                }

                if (isWatchRoute && adEndedTimestamp === 0) {
                    if (video.readyState === 0 && video.currentTime === 0 && !video.ended && !explicitPauseRequested) {
                        watchZeroStateStartMs = watchZeroStateStartMs || nowMs;
                        if (nowMs - watchZeroStateStartMs >= 4200 && recoveredColdWatchUrl !== currentWatchUrl) {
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
            v.currentTime = Math.max(0, Number(sec));
            updateMediaSession(true);
        }
    };

    window.__af_seek_relative = function (deltaSec) {
        const v = getPrimaryVideo();
        if (v && isFinite(deltaSec)) {
            const target = Math.max(0, Math.min(v.duration || 999999, v.currentTime + Number(deltaSec)));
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
            let key = '0:0:0:0';
            let payload = { type: 'player_bounds', left: 0, top: 0, right: 0, bottom: 0 };
            if ((isWatchPage || isShortsPage) && !isFullscreen && !inMini) {
                const pc = document.getElementById('player-container-id') || getPrimaryVideo();
                if (pc) {
                    const r = pc.getBoundingClientRect();
                    if (r.height > 80 && r.width > 80) {
                        const left = Math.max(0, Math.round(r.left));
                        const top = Math.max(0, Math.round(r.top));
                        const right = Math.max(left, Math.round(r.right));
                        const bottom = Math.max(top, Math.round(r.bottom));
                        key = left + ':' + top + ':' + right + ':' + bottom;
                        payload = { type: 'player_bounds', left: left, top: top, right: right, bottom: bottom };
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

    function reportLayoutState() {
        const video = getPrimaryVideo();
        const pathname = window.location.pathname || '';
        const isShortsPage = updatePageContextClasses();
        const isWatchPage = pathname.startsWith('/watch') || isShortsPage;

        const miniPlayerEl = document.querySelector('ytm-miniplayer, .ytm-miniplayer');
        const isMiniPlayer = !!(miniPlayerEl && isElementTrulyVisible(miniPlayerEl));
        const isPlaying = video ? (!video.paused && !video.ended && (isWatchPage || isMiniPlayer)) : false;
        const isFullscreen = isCurrentlyFullscreen();
        const controlsVisible = arePlayerControlsVisible();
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
            controlsVisible !== lastControlsVisibleState) {
            lastMiniPlayerState = isMiniPlayer;
            lastFullscreenState = isFullscreen;
            lastPlayingState = isPlaying;
            lastWatchState = isWatchPage;
            lastVerticalState = isVertical;
            lastShortsState = isShortsPage;
            lastControlsVisibleState = controlsVisible;

            sendToNative({
                type: 'layout_state',
                isMiniPlayer: isMiniPlayer,
                isFullscreen: isFullscreen,
                isPlaying: isPlaying,
                isWatchPage: isWatchPage,
                isVertical: isVertical,
                isShortsPage: isShortsPage,
                controlsVisible: controlsVisible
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
        document.documentElement.classList.toggle('af-pip-mode', isActive);
        if (document.body) document.body.classList.toggle('af-pip-mode', isActive);
        const v = getPrimaryVideo();
        if (isActive && v && !v.ended) {
            if (!v.paused) userWantsPlayback = true;
            else if (userWantsPlayback && !explicitPauseRequested) v.play().catch(function () { });
        }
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

    window.__af_exit_fullscreen = function () {
        markFullscreenTransition();
        document.documentElement.classList.remove('af-pseudo-fullscreen');
        if (document.body) document.body.classList.remove('af-pseudo-fullscreen');
        if (document.fullscreenElement || document.webkitFullscreenElement) {
            if (document.exitFullscreen) document.exitFullscreen().catch(function () { });
            else if (document.webkitExitFullscreen) document.webkitExitFullscreen().catch(function () { });
        }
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
            if (document.body) document.body.classList.remove('af-pseudo-fullscreen');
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
        const miniPlayerEl = document.querySelector('ytm-miniplayer, .ytm-miniplayer');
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
    let lastMutationCheckMs = 0;

    function scheduleStateRefresh(immediate) {
        if (immediate) {
            if (scheduledRaf) {
                cancelAnimationFrame(scheduledRaf);
                scheduledRaf = 0;
            }
            lastMutationCheckMs = Date.now();
            handleVideoAdState();
            return;
        }
        if (scheduledRaf) return;
        const now = Date.now();
        if (now - lastMutationCheckMs < 140) return;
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
            }
        }
        scheduleStateRefresh(false);
    });

    function startObserving() {
        const root = document.body || document.documentElement;
        if (root) {
            try {
                observer.observe(root, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['class']
                });
            } catch (e) { }
            applyCurrentTheme();
            handleVideoAdState();
        } else {
            setTimeout(startObserving, 80);
        }
    }
    startObserving();

    window.__af_reinit_shields = function () {
        applyCurrentTheme();
        handleVideoAdState();
        optimizePlaybackQuality();
        updateMediaSession(true);
        loadSponsorSegmentsForVideo(extractCurrentVideoId());
    };

    function onNavigationTransition() {
        const wasShorts = document.documentElement.classList.contains('af-shorts-page');
        const nowShorts = updatePageContextClasses();
        applyCurrentTheme();
        handleVideoAdState();
        if (!wasShorts && nowShorts) {
            setTimeout(function () {
                updatePageContextClasses();
                window.dispatchEvent(new Event('resize'));
            }, 80);
        }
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
        if (a && a.href && (a.href.startsWith('intent://') || a.href.startsWith('vnd.youtube:'))) {
            e.preventDefault();
            e.stopPropagation();
            let fallback = 'https://m.youtube.com';
            const match = a.href.match(/intent:\/\/([^#]+)/);
            if (match) fallback = 'https://' + match[1];
            window.location.href = fallback;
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
