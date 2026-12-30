# Desktop‑2FA Watch — visual proposal 01

**Status: awaiting owner review; no application implementation or installation.**

Branch: `design/watch-visual-proposal`, separate worktree
`.worktrees/watch-visual-proposal`, based on tested receiver source
`8882bf5191a3808a8ad40f66ad8e6bfd7c999b6a`. All proposal files are under this
directory. The running Watch APK, receiver worktree, app/native sources, Gradle,
storage, protocol, permissions and session policy are unchanged.

## Review the proposal

- Open [index.html](index.html) directly in a browser. It works offline, without a
  server, package installation, vault access, network calls or persistent state.
- [Overview](overview.png): the default two-shape comparison.
- [Screen board](screen-board.png) and [PDF](screen-board.pdf): six key states in
  both shapes, suitable for a side-by-side review.
- [Confirmed save with cleanup pending](saved-with-cleanup.png): deliberately
  separates durable-save success from a connection/resource warning.
- [Narrow review viewport](mobile-review.png): the proposal page on a 390px-wide
  browser. This is not a Watch device screenshot.

Screen copy stays English, matching current Watch/Desktop conventions; the review
page and explanations are Polish. The 20 selectable states include account list,
code detail, locked/setup/add-account, busy, manual address/port, permission,
pairing, review, saved, saved-with-cleanup, unknown, declined, empty, storage error,
read-only recovery and v2 activation. The ambient view is a visual study, not a
new always-on feature. Long views scroll within the Watch outline.

Switch 6/8 digits, 100%/130% text, expiring-code colors and reduced motion. The
50-account selector renders all 50 synthetic metadata rows in review. Counts are
illustrative, including a 49-added/1-existing scenario; they are not results of
the pending physical 50-account transfer.

Password/key fields are non-editable illustrations; pairing is masked. All
displayed account codes are static `123 456`/`1234 5678` placeholders, not computed
TOTP. No real account data, secret, clipboard operation or existing vault is used.
The external “Pokaż zakończenie demonstracji” control advances a mock state; an
elapsed animation never claims an actual operation succeeded.

## Direction proposed for approval

1. Retain the approved d2FA mark and graphite/blue Desktop palette. Use a darker
   near-black Watch background and subdued surfaces; avoid large decorative
   gradients inside the OLED screen.
2. Make codes the strongest element. Account labels and remaining time are
   secondary; detailed metadata belongs in detail/review rather than every row.
   Code grouping is display-only, preserving six/eight-digit parameter semantics.
3. Use a single main scroll surface per screen. Round views center short text
   and reserve wider top/bottom margins; square views use the corner space.
   The blue scroll cue and partial next card indicate continuation.
4. Put the main unlock/review/saved action in the initial viewport at the default
   size. Larger text and long warnings grow vertically instead of clipping
   horizontally; a native implementation must revalidate this on smaller devices.
5. Show indeterminate activity with a fixed operation description. No invented
   percentage or duration. Lock remains available and does not imply rollback of
   a write already started. Reduced motion keeps a static arc plus label.
6. Use green only for a confirmed save, amber for uncertainty/cleanup and red for
   storage attention. Words/icons accompany color. A cleanup warning never
   replaces the saved outcome or suggests resending.

The exact preview values are recorded in [tokens.json](tokens.json). Main copy
is 12 logical preview pixels or larger, buttons 14 and codes 23–35, with limited
10–11px auxiliary time/kicker/status labels. All Watch buttons have at least
48×48 logical preview-pixel targets. HTML pixels model intended dp/sp roles but
are not measurements or accessibility certification on Wear OS hardware.
Native text scaling, TalkBack, burn-in behavior, rotary focus and touch geometry
still require Compose/device verification after visual approval. No font files
are downloaded; installed font fallbacks can vary by review computer.

## Brand provenance — checked 2026-12-30

The asset is copied byte-for-byte, not redrawn/recolored, from:

- Desktop `src/desktop_2fa/app/resources/desktop2fa.png`, source
  `d24b7cb46131b46663ed6581bf01c36ed1e8f141`; `app/branding.py` uses its ICO
  counterpart, and `scripts/generate_gui_icon.py` documents the approved PNG.
- Website `public/branding/d2fa-logo.png`, source
  `9f41a88822ba6c42937d2dd6701b74769e44bf68`; `src/components/Brand.astro` uses
  that PNG, not the older shield SVGs remaining elsewhere in the repository.
- The live public [website logo](https://desktop-2fa.org/branding/d2fa-logo.png)
  downloaded read-only matches both local PNGs and this asset. The live homepage
  also references that path. Website repository and published-source commit
  identity are not assumed to be identical merely from the asset match.

All three original PNG SHA256 values and the copy are:
`1d0ae987862d2439c1c375ee23338b34e991b906b206d3641c08b5714b29b04c`.
CSS crops only the surrounding dark canvas for presentation, using the existing
website's brand-container approach; source pixels/aspect ratio stay unchanged.
Desktop and website repositories were accessed read-only.

Palette references: Desktop `src/desktop_2fa/app/window.py` and `vault_window.py`
(`#0d1117`, `#161b22`, `#e6edf3`, `#aab7c5`, `#1f6feb`, `#58a6ff`); website
`src/styles/global.css` and `landing.css`. Review reference:
[desktop-2fa.org](https://desktop-2fa.org/). Native layout guidance:
[Wear OS accessibility](https://developer.android.com/training/wearables/accessibility)
and [Wear buttons](https://developer.android.com/design/ui/wear/guides/m2-5/components/buttons).

## Behavior boundaries for a later implementation

This proposal does not authorize applying a theme to the tested APK. Approval
would precede a separate implementation and native checks. In particular:

- No changes to cryptography/KDF, vault format, password rules/confirmation,
  session limits, existing receiver-only gating or default offline behavior.
- Connecting, permission and pairing do not approve accounts. The demo Allow
  action returns to the manual form and requires another explicit Connect.
- Review keeps issuer/account, algorithm, digits, period and add/skip outcome for
  every account. No key/code appears in review.
- SAVED stays separate from UNKNOWN and cleanup. No automatic resend, replay,
  rollback claim, or background session continuation is proposed.
- Recovery stays read-only and cannot overwrite the main vault. Activation keeps
  older-reader, original-password, safety-copy and rollback/backup limitations.
- No new system-UI permission design: the permission panel illustrates the point
  in the flow; Android renders the real prompt.

## Checks and exports

`node --check app.js`, `node --check render.cjs`, whitespace review and
`git diff --check` passed. Rendering in headless installed Chrome uses an isolated
temporary profile, local files and a route blocker for external requests.
The renderer checks page/panel horizontal overflow, broken images, script errors,
minimum Watch target dimensions and preservation of the explicit Connect
boundary. Its [report](review-checks.json) records the exact combinations.

Final result: **160 rendered combinations** (20 states × 2 shapes × 2 numeral
lengths × 2 text scales), zero geometry findings, script errors, broken images or
attempted external requests. All 50 review metadata rows remained available.
The review page also had no horizontal overflow at 1440, 930, 390 and 320px
browser widths. The PDF has one page. Final manual visual inspection covered
the overview, screen board and separate saved-with-cleanup illustration.

[Contrast checks](contrast-checks.json) cover six principal flat text/background
pairs: 4.63:1 for white on primary blue, 8.83:1 for secondary card text and 17.06:1
for main text. These calculations are not a complete native accessibility audit.

An initial visual review found default round-screen actions below the fold;
lock/busy/review/saved layouts were compacted and re-rendered. Source CSS was
formatted for review. No Gradle builds, APK changes, ADB calls or physical-device
tests were performed for this visual proposal.

Optional export recreation uses an existing local Playwright installation; this
directory adds no npm dependencies to the application or the source repositories:

```powershell
$env:D2FA_DESIGN_PLAYWRIGHT = 'C:/path/to/existing/node_modules/playwright'
$env:D2FA_DESIGN_BROWSER = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
node docs/design/watch-v1/render.cjs
```

Review scope: approve or adjust palette, card density, round/square spacing,
numeral styling, operation/result presentation and logo placement. Hardware sizes
other than the 240×240 logical baseline and actual system keyboard rendering
remain to be validated during the later native implementation.
