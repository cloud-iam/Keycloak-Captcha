package com.cloudiam.keycloak.captcha.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * Page object for the "forgot password" form ({@code #kc-reset-password-form}). The ALTCHA widget is
 * injected by {@code captcha-inject.js} and solves the proof-of-work on submit when JavaScript is enabled.
 */
public class CaptchaResetCredentialsPage {

    private static final By RESET_FORM = By.id("kc-reset-password-form");
    private static final By USERNAME_INPUT = By.id("username");
    private static final By SUBMIT_BUTTON = By.cssSelector("#kc-reset-password-form [type='submit']");
    private static final By ALTCHA_WIDGET = By.cssSelector("#kc-reset-password-form altcha-widget");

    private final WebDriver webDriver;
    private final WebDriverWait wait;

    public CaptchaResetCredentialsPage(WebDriver webDriver) {
        this.webDriver = webDriver;
        this.wait = new WebDriverWait(webDriver, Duration.ofSeconds(30));
        this.wait.ignoring(StaleElementReferenceException.class);
    }

    public CaptchaResetCredentialsPage assertLoaded() {
        wait.until(ExpectedConditions.visibilityOfElementLocated(RESET_FORM));
        return this;
    }

    public void submit(String username) {
        wait.until(ExpectedConditions.elementToBeClickable(USERNAME_INPUT)).sendKeys(username);
        webDriver.findElement(SUBMIT_BUTTON).click();
    }

    public boolean isAltchaWidgetInjected() {
        return !webDriver.findElements(ALTCHA_WIDGET).isEmpty();
    }

    /** Waits until the form is gone, i.e. Keycloak accepted it and moved on. */
    public void waitUntilSubmitted() {
        wait.until(ExpectedConditions.invisibilityOfElementLocated(RESET_FORM));
    }
}
