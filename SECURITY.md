# Security Policy

## Supported versions

| Version | Supported |
| --- | --- |
| 0.1.x | Yes |

## Reporting a vulnerability

Report it privately through GitHub's [private vulnerability reporting](https://github.com/aa-blinov/romaddit/security/advisories/new), or through the contact method listed on the repository owner's profile.

Please include:

- what the problem is, and which file, hook, or patcher anchor is involved,
- how to reproduce it, including the Reddit APK version and Android version,
- the impact you expect.

You should get an acknowledgement within a few days. If the report is valid, a fix and a release follow; if it is not, you will be told why.

## What counts as a vulnerability

The security surface of this project is:

- **The embedded runtime hooks and settings storage inside the host Reddit process**, including any path where a hook could leak data, bypass a toggle, or weaken the host app.
- **The telemetry filter (`TelemetryUrlFilter` / `TelemetryInterceptor`)**, including any blocked analytics endpoint that slips through to a remote host or any core API endpoint erroneously intercepted.
- **The share URL sanitizer (`ShareUrlSanitizer`)**, including URL parsing bugs or unsafe rewrites.
- **The bytecode patcher (`:patcher`)**, including anchor mis-resolution or unexpected code injection across host DEX files.
- **The landing page and release pipeline**, including script injection, dependency compromise, and release artifact tampering.

A bug that makes a feature misbehave in a way a user can trigger is a bug, and is welcome as an issue. A bug that lets someone who should not have access reach data they should not see, exfiltrate telemetry, or execute unintended code in the host app is a vulnerability and should be reported privately.

## What is not a vulnerability

- A known limitation on an unsupported Reddit base APK version.
- A missing hardening that has no exploit path.
- A finding that depends on an already-compromised device or a modified APK from a third-party mirror.
- The expected Android warning for a self-signed release certificate; see `docs/disclaimer.md`.
