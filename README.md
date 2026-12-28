![Keycloak Captcha](.github/assets/banner.png)

[![build](https://github.com/cloud-iam/Keycloak-Captcha/actions/workflows/build.yml/badge.svg)](https://github.com/cloud-iam/Keycloak-Captcha/actions/workflows/build.yml)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/cloud-iam/Keycloak-Captcha/badge)](https://scorecard.dev/viewer/?uri=github.com/cloud-iam/Keycloak-Captcha)
[![license](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![keycloak](https://img.shields.io/badge/Keycloak-26.8.2%2B-4d4d4d)](https://www.keycloak.org)

> [!NOTE]
> 🎄 This extension is part of the [Cloud-IAM Advent Calendar](https://www.cloud-iam.com/advent-calendar): one new
> open-source Keycloak extension every week until December 24th. Check it out for the next ones!

**An invisible captcha for Keycloak's login, forgot password and registration forms.** The browser solves a small
proof-of-work in the background and sends the answer with the form: users see nothing, and scripts that don't solve
it are turned away before Keycloak looks at the password, username or email.

The widget ([ALTCHA](https://altcha.org)) is served by Keycloak itself: no third-party service, no API key,
nothing leaves your server.

> [!TIP]
> Don't want to run Keycloak yourself? This extension is available on [Cloud-IAM](https://www.cloud-iam.com)'s
> managed Keycloak.

## Contents

- [Why](#why)
- [Features](#features)
- [How it works](#how-it-works)
- [Getting started](#getting-started)
  - [Installation](#installation)
  - [Setup](#setup)
  - [Try it locally](#try-it-locally)
- [Reference](#reference)
- [Security model](#security-model)
  - [Known limits](#known-limits)
- [Troubleshooting](#troubleshooting)
- [FAQ](#faq)
- [Build from source](#build-from-source)
- [Issues and contributions](#issues-and-contributions)
- [License](#license)

## Why

Keycloak's forms are open to anyone on the internet, and bots use them:

- **credential stuffing** on the login form, with leaked username and password lists;
- **fake sign-ups**, and **email enumeration** through the registration form ("this email is already used");
- **reset email floods** through the forgot password form.

Keycloak's built-in captcha is Google reCAPTCHA, on the registration form only, and it sends your users' data
to Google. This extension
protects all three forms, runs entirely on your server, and asks nothing of your users.

## Features

- **Three forms**: login, forgot password and registration, each protected by a drop-in replacement for the
  Keycloak step it extends
- **Invisible**: no checkbox, no puzzle, no extra page; the answer is sent with the form, in the same submit
- **Checked first**: when the proof-of-work fails, the password, username or email isn't checked, so the page never
  reveals whether an account exists
- **One attempt per solution**: each answer is kept in Keycloak's login session and accepted once, in that session
  only, even under concurrent requests
- **Self-hosted**: the ALTCHA widget is bundled and served by Keycloak; it works air-gapped
- **Keeps your flow**: the steps extend Keycloak's own, so 2FA, passkeys, "forgot password" and "register" links keep
  working
- **Observable**: failures are Keycloak events (error `captcha_failed`)
- **Themed**: injected into your realm's login theme; messages in English and French

## How it works

```mermaid
sequenceDiagram
    participant B as Browser
    participant K as Keycloak + extension
    B->>K: open the login page
    K->>K: pick a random number, keep it in the login session
    K-->>B: login form + challenge: sha256(salt + number)
    B->>B: on submit, the widget finds the number
    B->>K: username, password + the number
    K->>K: number = the one kept in the session? forget it either way
    alt right number
        K->>K: check the password as usual
    else missing or wrong
        K-->>B: same form, captcha error and a new challenge (password not checked)
    end
```

The forgot password and registration forms work the same way.

## Getting started

### Installation

You need **Keycloak 26.8.2 or later**, served over **HTTPS** (or `localhost`): the widget needs the browser's Web
Crypto API, which only works in a secure context.

1. Download `keycloak-captcha-<version>.jar` from the
   [latest release](https://github.com/cloud-iam/Keycloak-Captcha/releases).
2. Copy it into `$KEYCLOAK_HOME/providers/` (`/opt/keycloak/providers/` in the container image).
3. Run `kc.sh build` if you use optimized startup, then restart Keycloak.

You can verify the source of a jar with `gh attestation verify keycloak-captcha-<version>.jar --repo cloud-iam/Keycloak-Captcha`.

With Docker:

```dockerfile
FROM quay.io/keycloak/keycloak:26.8.4
COPY keycloak-captcha-*.jar /opt/keycloak/providers/
RUN /opt/keycloak/bin/kc.sh build
```

The extension doesn't change any realm on its own: choose the forms to protect below.

### Setup

For each form, copy Keycloak's built-in flow and swap one step. The copy keeps everything else your realm relies
on (cookie login, 2FA, identity provider redirection).

| Flow to duplicate | Step to replace | With | Bind as |
|---|---|---|---|
| `browser` | Username Password Form | **CAPTCHA Username Password Form** | Browser flow |
| `reset credentials` | Choose User | **CAPTCHA Choose User** | Reset credentials flow |
| `registration` | Registration User Creation | **CAPTCHA Registration User Creation** | Registration flow |

For the login form, in the admin console:

1. *Authentication* > *Flows*: on the `browser` row, *⋮* > *Duplicate*.
2. Open the copy. In its *forms* sub-flow, delete *Username Password Form*.
3. On the *forms* row, *+* > *Add execution* > *CAPTCHA Username Password Form*.
4. **Drag it back to the top of the sub-flow**, above *Browser - Conditional 2FA* (*Browser - Conditional OTP* in
   realms created with an older Keycloak). New steps are added last, and below the 2FA condition no user is known
   yet, so 2FA would be skipped without any error.
5. Set it to *Required*.
6. *Action* > *Bind flow* > *Browser flow*.

![The copied browser flow, with CAPTCHA Username Password Form first in the forms sub-flow](.github/assets/flow.png)

The other two forms work the same way:

- **Forgot password**: the step is at the top level of the flow: use the flow page's *Add step* button, then drag
  it to the top.
- **Registration**: the step is in the *registration form* sub-flow (*+* > *Add execution*): drag it to the top.

Also turn on *User registration* and *Forgot password* in *Realm settings* > *Login* if they are off.

### Try it locally

```bash
mvn package -DskipTests   # or download the jar from the releases

docker run --rm -p 8080:8080 \
  -e KC_BOOTSTRAP_ADMIN_USERNAME=admin -e KC_BOOTSTRAP_ADMIN_PASSWORD=admin \
  -v "$PWD"/target/keycloak-captcha-1.0.0-SNAPSHOT.jar:/opt/keycloak/providers/keycloak-captcha.jar \
  quay.io/keycloak/keycloak:26.8.4 start-dev
```

1. Open http://localhost:8080/admin (`admin` / `admin`), create a realm `demo` and a user with a password.
2. Follow the [setup](#setup) for the login form.
3. Open http://localhost:8080/realms/demo/account and sign in: nothing visible changes.
4. Now turn JavaScript off in the browser and try again: *The CAPTCHA challenge was not completed*, and the
   password isn't checked. The failure shows in *Events* if user events are saved.

## Reference

| Step | Provider id | Extends |
|---|---|---|
| CAPTCHA Username Password Form | `ciam-captcha-username-password` | Username Password Form |
| CAPTCHA Choose User | `ciam-captcha-reset-credentials` | Choose User |
| CAPTCHA Registration User Creation | `ciam-captcha-reg-user-creation` | Registration User Creation |

Each step has one optional setting (the gear icon in the flow):

| Setting | Config key | Default | |
|---|---|---|---|
| PoW max number | `max.number` | `50000` | Upper bound of the number to find: the average work per attempt grows linearly with it, for users too. Values below 1 fall back to the default. |

A challenge lives as long as the login session (the realm's *Login timeout*).

**Events**: a failure is recorded as `LOGIN_ERROR`, `RESET_PASSWORD_ERROR` or `REGISTER_ERROR` with error
`captcha_failed`. It doesn't count as a failed login for brute-force detection.

**Messages**: `captchaResponseMissing` (no answer sent) and `captchaVerificationFailed` (wrong or already used
answer), in English and French. Override them in a custom login theme, or in *Realm settings* > *Localization*.

**Themes**: the widget is added to the forms with ids `kc-form-login`, `kc-reset-password-form` and
`kc-register-form`, as in Keycloak's own login themes. A custom theme must keep these ids.

## Security model

- **The answer never leaves the server**: the browser gets `sha256(salt + number)`; the number stays in the login
  session.
- **Single use**: checking an answer forgets it, right or wrong. A right answer is also claimed in Keycloak's
  single-use store, the one that makes reset-password links single-use, so parallel requests can't reuse it.
- **Bound to the session**: an answer works only in the login session it was issued to, and only for the last
  challenge shown there.
- **Checked first, fails closed**: a missing, malformed or wrong answer is refused before Keycloak looks at the
  password, username or email.
- **No free lockouts**: a failed captcha isn't counted by brute-force detection, so it can't be used to lock someone
  else's account.

### Known limits

> [!WARNING]
> - **Scripts that solve it get through.** At the default `max.number`, a script computing the proof-of-work itself
>   needs a few milliseconds per attempt; a headless browser, about what a user's browser needs. The captcha stops
>   scripts that don't solve it and makes every attempt need its own solution; it doesn't make solving expensive.
> - **No rate limiting.** Use Keycloak's brute-force detection and your reverse proxy.
> - **Only these three forms.** Other ways Keycloak checks a username or password have no captcha:
>   - the token endpoint's password grant (*Direct access grants*): keep it off on your clients;
>   - SAML ECP, which uses the direct grant flow;
>   - a client whose *Authentication flow overrides* point to a flow without the captcha;
>   - the *first broker login* re-authentication (*Verify Existing Account by Re-authentication*);
>   - *Organization Identity-First Login*, if Organizations is on: it looks up the username before the captcha step.
> - **Form actions placed after ours still run.** When the proof-of-work fails on registration, the built-in checks
>   are skipped, but a form action placed after ours still shows its own errors. Keep ours first.
> - **JavaScript is required**, and HTTPS with it.
> - **ALTCHA 2.x.** The bundled widget is ALTCHA 2.3.0, the last 2.x release.

## Troubleshooting

Set `com.cloudiam` to `DEBUG` to log each failure and its cause.

| Message or symptom | Cause and fix |
|---|---|
| *The CAPTCHA challenge was not completed* | The browser sent no answer: JavaScript is off, or the widget didn't load. Check that `/resources/<version>/login/<theme>/altcha/altcha.umd.min.js` answers 200. If the realm sets its own Content Security Policy, allow same-origin scripts and `blob:`/`data:` workers |
| *CAPTCHA verification failed* | The answer didn't match the challenge pending in the session: the form was submitted twice, or from an old tab. The page shows a new challenge; submitting again works |
| The form never submits | The page isn't served over HTTPS, so Web Crypto is unavailable |
| No captcha on the page | The realm still uses the built-in flow, or a custom theme renamed the form: check the flow binding and the form ids |
| 2FA no longer asked | The CAPTCHA step is below the conditional 2FA sub-flow: drag it back to the top |

## FAQ

**Why not reCAPTCHA or hCaptcha?** They send your users' data to a third party and may show puzzles. This one runs on
your server and shows nothing.

**Does it stop every bot?** No: a bot that computes the proof-of-work gets through, at a small cost per attempt. It
stops the scripts that don't, and keeps a single solution from being replayed. See [known limits](#known-limits).

**Can I make it harder?** Raise `max.number`. The average time to solve grows linearly with it, for your users too,
especially on low-power devices.

**Does it work with my theme?** Yes, as long as the theme keeps Keycloak's form ids (see [reference](#reference)).
The widget is hidden: nothing changes on screen.

**Why replace Keycloak's steps instead of adding a step before them?** The proof-of-work is checked on the same submit
as the credentials, so a solution can't unlock the form for the rest of the session, and users see no extra page.

## Build from source

Requires Java 21 and Docker (to run the integration tests):

```bash
mvn verify                          # build and run the tests
mvn package -DskipTests             # jar only: target/keycloak-captcha-*.jar
KEYCLOAK_VERSION=26.8.2 mvn verify  # test against a given Keycloak version
```

The integration tests run a real Keycloak with the extension: a client that solves the proof-of-work itself
(replay, other session, concurrency, events, brute force), and real Chrome on the three forms.

## Issues and contributions

Bug reports and feature requests are welcome as [issues](https://github.com/cloud-iam/Keycloak-Captcha/issues).
We don't accept pull requests for now.

Found a vulnerability? Please don't open an issue: see [SECURITY.md](SECURITY.md).

## License

[Apache License 2.0](LICENSE). The bundled ALTCHA widget is under the MIT License: see [NOTICE](NOTICE).

---

Built and maintained by [Cloud-IAM](https://www.cloud-iam.com), managed Keycloak.
Follow us on [LinkedIn](https://www.linkedin.com/company/cloudiam) and [X](https://x.com/cloud_iam_com).
