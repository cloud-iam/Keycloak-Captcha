# Vendored ALTCHA widget

`altcha.umd.min.js` is a **verbatim, self-hosted copy** of the ALTCHA web component.
It is served same-origin (no third-party CDN) so the extension stays GDPR-friendly,
CSP-clean and works air-gapped.

## Provenance

| | |
|---|---|
| Package | [`altcha`](https://www.npmjs.com/package/altcha) (https://altcha.org) |
| **Version** | **2.3.0** (pinned) |
| Source file | `dist/altcha.umd.cjs` from the npm tarball |
| Tarball | `https://registry.npmjs.org/altcha/-/altcha-2.3.0.tgz` |
| Tarball integrity | `sha512-vl8I0dQvSQB7/Mx09XuWZ1+LdSP7vEda6OLbg9kUQ2ZO2LT7MzgUyLK7Iips+GAV6c0ntVcS1XWOqhEPpwbDhQ==` |
| `altcha.umd.min.js` sha256 | `0f557a9f535a15acbe0fc7abb4fe896502a6d4c27de1c4145cfa001d0d2be099` |
| License | MIT (see `LICENSE.txt` in the upstream package) |

The file is copied **byte-for-byte** from `dist/altcha.umd.cjs`; only the file
extension is changed (`.cjs` → `.js`) so Keycloak's resource server returns
`text/javascript`. No edits to the contents.

## Why the UMD build (and why v2, not v3)

- **UMD, not ESM**: this build is a classic IIFE that self-registers the
  `<altcha-widget>` custom element on load. It is added with
  `LoginFormsProvider.addScript(...)`, which Keycloak renders as a non-module
  `<script type="text/javascript">`.
- **Self-contained / air-gap**: the proof-of-work Web Workers are created from inline
  `data:`/`blob:` URLs, so no extra worker file is fetched and nothing leaves the origin.
- **v2.3.0, not v3.x**: ALTCHA v3 dropped the `challengejson` attribute (replaced by
  `challenge`) and moved the bundle to `dist/main/`. The extension passes the
  challenge inline via `challengejson`, so it pins the latest pre-v3 release that
  still supports that API. Bumping to v3 needs code changes.

## Update procedure

1. Pick the target version `X.Y.Z` (stay on the `2.x` line while `challengejson` is used).
2. Download and verify the tarball:
   ```bash
   curl -sL https://registry.npmjs.org/altcha/-/altcha-X.Y.Z.tgz -o altcha.tgz
   tar -xzOf altcha.tgz package/dist/altcha.umd.cjs > altcha.umd.min.js
   ```
3. Replace `altcha.umd.min.js`, then update the **Version** / integrity / sha256 rows above.
4. Re-run the module build and the browser end-to-end tests.
