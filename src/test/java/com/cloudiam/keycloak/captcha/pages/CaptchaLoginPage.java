package com.cloudiam.keycloak.captcha.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * Page object for the CAPTCHA-protected username/password login form
 * ({@code #kc-form-login}). The ALTCHA widget is injected by {@code captcha-inject.js}
 * and solves the proof-of-work on submit when JavaScript is enabled.
 */
public class CaptchaLoginPage {

    private static final By LOGIN_FORM = By.id("kc-form-login");
    private static final By USERNAME_INPUT = By.id("username");
    private static final By PASSWORD_INPUT = By.id("password");
    private static final By LOGIN_BUTTON = By.id("kc-login");
    private static final By RESET_CREDENTIALS_LINK = By.cssSelector("a[href*='reset-credentials']");
    private static final By REGISTRATION_LINK = By.cssSelector("a[href*='registration']");
    private static final By ALTCHA_WIDGET = By.cssSelector("#kc-form-login altcha-widget");

    private final WebDriver webDriver;
    private final WebDriverWait wait;

    public CaptchaLoginPage(WebDriver webDriver) {
        this.webDriver = webDriver;
        this.wait = new WebDriverWait(webDriver, Duration.ofSeconds(30));
        this.wait.ignoring(StaleElementReferenceException.class);
    }

    public CaptchaLoginPage assertLoaded() {
        // visibilityOfElementLocated already asserts present AND displayed (re-locating, ignoring
        // staleness). Calling isDisplayed() on the returned element outside the wait would race a
        // form re-render.
        wait.until(ExpectedConditions.visibilityOfElementLocated(LOGIN_FORM));
        return this;
    }

    public void signIn(String username, String password) {
        wait.until(ExpectedConditions.elementToBeClickable(USERNAME_INPUT)).sendKeys(username);
        webDriver.findElement(PASSWORD_INPUT).sendKeys(password);
        webDriver.findElement(LOGIN_BUTTON).click();
    }

    public void goToResetCredentials() {
        wait.until(ExpectedConditions.elementToBeClickable(RESET_CREDENTIALS_LINK)).click();
    }

    public void goToRegistration() {
        wait.until(ExpectedConditions.elementToBeClickable(REGISTRATION_LINK)).click();
    }

    /**
     * Whether the ALTCHA widget has been injected into the login form. Reflects that
     * {@code captcha-inject.js} ran — i.e. JavaScript is enabled.
     */
    public boolean isAltchaWidgetInjected() {
        return !webDriver.findElements(ALTCHA_WIDGET).isEmpty();
    }

    public boolean isStillOnLoginForm() {
        return !webDriver.findElements(LOGIN_FORM).isEmpty();
    }
}
