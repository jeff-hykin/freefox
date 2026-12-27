# FreeFox

A long-term fork of **Firefox for Android (Fenix)** with built-in support for opening **Freenet** links seamlessly like normal web pages—handling all relay/gateway routing transparently.

## What FreeFox Does

Open any Freenet link from the address bar, a webpage `<a href>`, a QR scanner, NFC tag, or another app (Telegram, Signal, email, etc.):

| Input link format | Automatically opens via relay |
| --- | --- |
| `free:<contract-key>` | `https://web.freenet.org/v1/contract/web/<contract-key>/` |
| `free://<contract-key>/path?q=1#frag` | `https://web.freenet.org/v1/contract/web/<contract-key>/path?q=1#frag` |
| `freenet://<contract-key>/...` or `freenet:<contract-key>` | `https://web.freenet.org/v1/contract/web/<contract-key>/...` |
| `free://web.freenet.org/v1/contract/web/<contract-key>/` | `https://web.freenet.org/v1/contract/web/<contract-key>/` |
| `free://127.0.0.1:7509/v1/contract/web/<contract-key>/` | `https://web.freenet.org/v1/contract/web/<contract-key>/` |
| `http://127.0.0.1:7509/v1/contract/web/<contract-key>/` | `https://web.freenet.org/v1/contract/web/<contract-key>/` |
| `http://localhost:7509/v1/contract/web/<contract-key>/` | `https://web.freenet.org/v1/contract/web/<contract-key>/` |
| `127.0.0.1:7509/v1/contract/web/<contract-key>/` (typed without scheme) | `https://web.freenet.org/v1/contract/web/<contract-key>/` |
| `https://freenet.org/open#<contract-key>/...` | `https://web.freenet.org/v1/contract/web/<contract-key>/...` |

Key details:
- **Preserves Base58 case sensitivity:** Freenet contract keys are parsed before URL host lowercasing so mixed-case keys are never corrupted.
- **Doesn't hijack local dev servers:** Only loopback port `7509` (Freenet's gateway port) or loopback `/v1/contract/web/...` paths are rewritten; `localhost:3000` / `127.0.0.1:8080` stay untouched.
- **Configurable Relay:** Go to **Settings → Advanced → Freenet relay** to point FreeFox at `https://web.freenet.org` (default), your own self-hosted `--hosted-mode` gateway (e.g. Tailscale Funnel), or a local on-device node (`http://127.0.0.1:7509`). Redirect loops are automatically prevented.
- **Side-by-side installable:** Uses package ID `org.jeffhykin.freefox` (no Mozilla `sharedUserId`), so it installs alongside official Firefox without conflicts.

## Long-Term Fork Architecture

Upstream Firefox for Android lives inside Mozilla's ~6 GB [`mozilla-firefox/firefox`](https://github.com/mozilla-firefox/firefox) monorepo (`mobile/android/fenix`). Rather than maintaining a bloated full-history fork that becomes painful to rebase, FreeFox uses the **patch-overlay architecture** (like IronFox / Fennec F-Droid):

- **`upstream.env`** — Pins the exact upstream `mozilla-firefox/firefox` `release` branch version & commit.
- **`overlay/`** — All new Freenet Kotlin code, unit tests, strings, and preference keys live in standalone files (**zero** merge conflicts with upstream).
- **`patches/`** — Only 4 tiny, surgical unified patches (`~55 lines added`) wiring Freenet into Fenix's manifest, request interceptor, intent receiver, address bar, settings menu, and app ID.
- **`.github/workflows/upstream-sync.yml`** — Weekly (and manually triggerable) GitHub Action that checks Mozilla's `release` branch, verifies all patches against the latest Firefox release, and automatically opens a Pull Request updating `upstream.env` (or files an issue if an upstream refactor requires a rebase).
- **`.github/workflows/build-apk.yml`** — Builds APKs using Mozilla's fast **artifact build** mode (`--enable-artifact-builds`, downloading prebuilt GeckoView AARs instead of compiling C++/Rust Gecko from scratch).

## Quick Commands

### Run unit tests (no Firefox clone needed)
```bash
cd standalone-tests && gradle test
```

### Verify patches apply cleanly to pinned Firefox
```bash
./scripts/fetch-upstream.sh --patch-check-only
./scripts/apply-patches.sh --check build/patch-check
```

### Pull latest upstream Firefox & patch locally
```bash
./run/update                # pulls latest Firefox release, 3-way-rebases drifted patches, updates upstream.env, syncs & patches build/firefox
./run/update --dry-run      # test against latest upstream without changing any files
./run/update --no-checkout  # update upstream.env & verify/refresh patches without cloning Firefox
./run/update --build Debug  # update, patch, and build the Debug APK in one command
```

### Build an Android APK locally
```bash
# First run (downloads Android SDK / Mozilla artifact build toolchain):
FREEFOX_BOOTSTRAP=1 ./scripts/build-apk.sh Debug

# Subsequent runs:
./scripts/build-apk.sh Debug           # outputs to dist/
./scripts/build-apk.sh Release         # release build
```

You can also trigger **Actions → Build FreeFox APK** directly on GitHub to build and download an APK without setting up Android build tools locally.

## License

Mozilla Public License 2.0 ([LICENSE](LICENSE)), matching upstream Firefox.
