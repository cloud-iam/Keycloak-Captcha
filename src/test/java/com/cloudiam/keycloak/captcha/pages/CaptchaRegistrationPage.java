package com.cloudiam.keycloak.captcha.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * Page object for the CAPTCHA-protected registration form ({@code #kc-register-form}).
 * The ALTCHA widget is injected by {@code captcha-inject.js}; on submit with JavaScript
 * enabled it solves the proof-of-work and fills the hidden {@code altcha} field.
 */
public class CaptchaRegistrationPage {

    private static final By REGISTER_FORM = By.id("kc-register-form");
    private static final By FIRST_NAME_INPUT = By.id("firstName");
    private static final By LAST_NAME_INPUT = By.id("lastName");
    private static final By EMAIL_INPUT = By.id("email");
    private static final By USERNAME_INPUT = By.id("username");
    private static final By PASSWORD_INPUT = By.id("password");
    private static final By PASSWORD_CONFIRM_INPUT = By.id("password-confirm");
    private static final By REGISTER_BUTTON = By.cssSelector("#kc-register-form input[type='submit']");
    private static final By ALTCHA_WIDGET = By.cssSelector("#kc-register-form altcha-widget");

    private final WebDriver webDriver;
    private final WebDriverWait wait;

    public CaptchaRegistrationPage(WebDriver webDriver) {
        this.webDriver = webDriver;
        this.wait = new WebDriverWait(webDriver, Duration.ofSeconds(30));
        this.wait.ignoring(StaleElementReferenceException.class);
    }

    public CaptchaRegistrationPage assertLoaded() {
        // visibilityOfElementLocated already asserts the form is present AND displayed, and the wait
        // ignores StaleElementReferenceException while re-locating. Calling isDisplayed() on the
        // returned element outside the wait would race the form's fail-closed re-render (Chrome then
        // reports "Node with given id does not belong to the document").
        wait.until(ExpectedConditions.visibilityOfElementLocated(REGISTER_FORM));
        return this;
    }

    public void register(String firstName, String lastName, String email, String username, String password) {
        wait.until(ExpectedConditions.elementToBeClickable(FIRST_NAME_INPUT)).sendKeys(firstName);
        webDriver.findElement(LAST_NAME_INPUT).sendKeys(lastName);
        webDriver.findElement(EMAIL_INPUT).sendKeys(email);
        webDriver.findElement(USERNAME_INPUT).sendKeys(username);
        webDriver.findElement(PASSWORD_INPUT).sendKeys(password);
        webDriver.findElement(PASSWORD_CONFIRM_INPUT).sendKeys(password);
        webDriver.findElement(REGISTER_BUTTON).click();
    }

    public boolean isAltchaWidgetInjected() {
        return !webDriver.findElements(ALTCHA_WIDGET).isEmpty();
    }

    public boolean isStillOnRegisterForm() {
        return !webDriver.findElements(REGISTER_FORM).isEmpty();
    }
}
