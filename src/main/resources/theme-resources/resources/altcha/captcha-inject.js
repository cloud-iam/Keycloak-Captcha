/*
 * CAPTCHA bootstrap.
 *
 * Appends a hidden <altcha-widget> into a Keycloak-rendered form whose template we
 * do not own (#kc-form-login, #kc-reset-password-form, #kc-register-form). Served same-origin as a plain,
 * auditable script: the per-request data (the public challenge and the target form
 * id) arrives as query parameters on this script's own URL, never as executable code.
 */
(function () {
    var self = document.currentScript;
    if (!self) {
        return;
    }
    var params = new URL(self.src).searchParams;
    var formId = params.get("form");
    var challengeJson = params.get("challenge");
    if (!formId || !challengeJson) {
        return;
    }
    var poll = setInterval(function () {
        var form = document.getElementById(formId);
        if (!form) {
            return;
        }
        if (!customElements.get("altcha-widget")) {
            return;
        }
        if (form.querySelector("altcha-widget")) {
            return;
        }
        clearInterval(poll);
        var widget = document.createElement("altcha-widget");
        widget.setAttribute("challengejson", challengeJson);
        widget.setAttribute("auto", "onsubmit");
        widget.setAttribute("hidefooter", "");
        widget.setAttribute("hidelogo", "");
        widget.style.display = "none";
        form.appendChild(widget);
    }, 50);
})();
