package com.pricepulse.pricepulse_backend.infrastructure.scraping;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitUntilState;
import com.pricepulse.pricepulse_backend.domain.exception.ScrapingException;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

@Component
public class PlaywrightHtmlFetcher {

    private static final Logger log = LoggerFactory.getLogger(PlaywrightHtmlFetcher.class);
    private static final Set<StoreType> WARMUP_REQUIRED_STORES = Set.of(StoreType.AJIO, StoreType.MYNTRA);

    private final boolean enabled;
    private final Path profileDir;

    public PlaywrightHtmlFetcher(@Value("${pricepulse.scraping.playwright-enabled:true}") boolean enabled) {
        this.enabled = enabled;
        this.profileDir = Paths.get(System.getProperty("java.io.tmpdir"), "pricepulse-chrome-profile");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public synchronized String fetchRenderedHtml(StoreType storeType, String canonicalUrl) {
        if (!enabled) {
            throw new ScrapingException("Playwright browser fallback is disabled for " + storeType, 403);
        }

        log.info("Launching Chrome persistent context for {} -> {}", storeType, canonicalUrl);

        try {
            Files.createDirectories(profileDir);
        } catch (Exception e) {
            throw new ScrapingException("Failed to initialize browser profile directory: " + e.getMessage(), e);
        }

        try (Playwright playwright = Playwright.create();
             BrowserContext context = launchPersistentContext(playwright)) {

            context.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");
            Page page = context.pages().isEmpty() ? context.newPage() : context.pages().get(0);

            if (WARMUP_REQUIRED_STORES.contains(storeType)) {
                warmUpStoreSessionIfNeeded(context, page, storeType, canonicalUrl);
            }

            Response response = page.navigate(canonicalUrl, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                    .setTimeout(30_000));

            int status = response != null ? response.status() : 200;
            if (status == 403 || status == 429 || status == 503) {
                throw new ScrapingException("Headless browser blocked by " + storeType + " (HTTP " + status + ")", status);
            }

            try {
                page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(10_000));
            } catch (PlaywrightException ignored) {
                // Proceed once main product XHRs finish even if analytics beacons stay open
            }
            page.waitForTimeout(2_000);

            String html = page.content();
            if (html == null || html.isBlank()) {
                throw new ScrapingException("Empty DOM returned by headless browser for " + storeType);
            }
            return html;
        } catch (ScrapingException ex) {
            throw ex;
        } catch (PlaywrightException ex) {
            throw new ScrapingException("Playwright render failed for " + storeType + ": " + ex.getMessage(), ex);
        }
    }

    private BrowserContext launchPersistentContext(Playwright playwright) {
        List<String> args = List.of(
                "--disable-blink-features=AutomationControlled",
                "--disable-http2",
                "--no-sandbox",
                "--disable-dev-shm-usage"
        );

        try {
            return playwright.chromium().launchPersistentContext(
                    profileDir,
                    new BrowserType.LaunchPersistentContextOptions()
                            .setChannel("chrome")
                            .setHeadless(true)
                            .setArgs(args)
                            .setLocale("en-IN")
                            .setViewportSize(1366, 768)
            );
        } catch (PlaywrightException chromeUnavailable) {
            log.debug("System Chrome channel unavailable, falling back to bundled Chromium: {}",
                    chromeUnavailable.getMessage());
            return playwright.chromium().launchPersistentContext(
                    profileDir,
                    new BrowserType.LaunchPersistentContextOptions()
                            .setHeadless(true)
                            .setArgs(args)
                            .setLocale("en-IN")
                            .setViewportSize(1366, 768)
            );
        }
    }

    private void warmUpStoreSessionIfNeeded(BrowserContext context, Page page, StoreType storeType, String canonicalUrl) {
        URI uri = URI.create(canonicalUrl);
        String origin = uri.getScheme() + "://" + uri.getHost() + "/";

        boolean hasValidSensorCookie = context.cookies(origin).stream()
                .anyMatch(c -> c.name.equals("_abck") && c.value != null && !c.value.contains("~-1~"));

        if (!hasValidSensorCookie) {
            log.info("Warming up {} origin session to initialize anti-bot cookies", storeType);
            page.navigate(origin, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                    .setTimeout(25_000));
            page.waitForTimeout(3_000);
        }
    }
}