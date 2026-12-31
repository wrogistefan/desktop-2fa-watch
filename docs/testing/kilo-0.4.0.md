# PR #113 Kilo dispositions — 2026-12-30

Initial review of `db3bc5ce098a8a41ad2f58e1f0ef77ff93c89947`:
2 warnings, 1 suggestion, no critical findings. Owner approval of the final
dispositions is required before merge. This document does not itself grant it.

## Local input during a bounded active receive

[Inline finding 5102946628](https://github.com/wrogistefan/desktop-2fa-watch/pull/113#discussion_r5102946628)
correctly identified ambiguity in "restore the original deadline". The explicit
owner decision is **15 minutes from the last local use**, including a real
touch/key/rotary event during an attempt. Freezing the deadline at Connect would
change that decision. The implementation therefore continues to renew only on
qualifying local input. Protocol/network events and termination do not renew it.

Clarify `docs/session-policy.md` and add a controlled-time regression covering
local approval near the old deadline, termination with the same remaining time,
and expiry at exactly 15 minutes after that approval. Existing passive-transfer
coverage remains. An unlocked interval may span almost 30 minutes from Connect
if the owner interacts near the end, but remains 15 minutes from the **last
input**, not 30. The native session deadline still independently bounds receiving.
No protocol/KDF change or fake local activity is introduced.

Disposition: clarify documentation/test the existing owner-approved policy;
do not adopt the proposed deadline freeze.

## Pending review / v2 activation screen-on ownership

[Inline finding 5102946637](https://github.com/wrogistefan/desktop-2fa-watch/pull/113#discussion_r5102946637).
The normal receive review is already inside an active attempt, but explicit
coverage also protects the review-only route. Add pending review and migration
confirmation to visible screen-on ownership. Use `reviewCandidate != null`,
not an arbitrary non-null owner retained during failed cleanup, to avoid keeping
the display on indefinitely after terminal states.

Add a physical-window test with an isolated empty encrypted v1 fixture: pending
activation holds the flag; declining drops it without changing storage; a new
confirmation still expires at local inactivity and clears both vault and flag.
Actual screen-off, departure and Lock continue to cancel pending confirmation;
no background review retention or implicit approval is added.

Disposition: fix with lifecycle/idle regression, keeping the fail-closed policy.

## Complete dark theming for both component libraries

[Inline finding 5102946648](https://github.com/wrogistefan/desktop-2fa-watch/pull/113#discussion_r5102946648).
The cited `surface`/`inverse*` roles belong to standard Material3 and are not
parameters of Wear Material3 `ColorScheme` 1.5.6. However the app uses both
libraries: standard outlined fields/text actions/progress and Wear actions/text.
Provide a standard `darkColorScheme` around the Wear theme and explicitly fill
all Wear palette roles, including error containers. Default standard Material3
roles now inherit a dark scheme; no unsupported Wear API is added.

Disposition: apply the intent using the actual APIs; compile and rerun native
synthetic visual checks. This is not a complete accessibility audit.

## Additional native layout verification

Use the same `WatchAccountCard` in the actual list and synthetic UI test. Bound
numeral size by available card width so all 6/8 digits fit a single line even
on a narrow round screen at 130% system text. Labels/actions retain full system
font scaling. The raw code string and generator parameters remain unchanged.
The test uses fixed demonstration values, never a vault secret or generated TOTP.

## Follow-up review of 9a66df6: numeral units

[Inline finding 5103063780](https://github.com/wrogistefan/desktop-2fa-watch/pull/113#discussion_r5103063780)
states that `BoxWithConstraintsScope.maxWidth` is pixels. In Compose this property
is `Dp`; raw pixel constraints are a separate property. Dividing its value by
pixel density again, as suggested, would incorrectly shrink text on dense screens.
Use the explicit `with(LocalDensity.current) { maxWidth.toSp() }` conversion instead
of hand-written font-scale arithmetic. This makes units unambiguous and uses
Compose's conversion. Extend the native test to density 1 and 2, both shapes,
100/130% text, 6/8 digits, and inspect actual text-layout overflow, not merely
the node's constrained bounds. No TOTP value or generation parameter changes.

Disposition: reject the incorrect pixel premise; make conversion explicit and
strengthen the runtime layout regression. Await owner approval before merge.

## Owner follow-up: literal manual-entry keyboard

All three account-wizard fields now explicitly exclude Autofill while mounted,
restoring the previous view policy on disposal. EditorInfo requests no suggestions,
no personalized learning and password/visible-password literal-entry variations,
without retaining correction/completion/capitalization flags. Visible names and
revealed keys remain readable; hidden keys remain masked. No field value is
logged or changed by this configuration. Device tests inspect only flags and
fixed headings, including the actual input-connection path for all three steps.
Keyboard providers still control their own chrome; no claim is made that app
flags can remove every vendor clipboard/voice button.

## Follow-up review of 0cd12b9: API-level false positive

The follow-up labels `EditorInfo.setInitialSurroundingText` API 31+ and predicts
`NoSuchMethodError` on minSdk 30. The authoritative
[Android API reference](https://developer.android.com/reference/android/view/inputmethod/EditorInfo#setInitialSurroundingText(java.lang.CharSequence))
explicitly lists **Added in API level 30**. The API-31 note below it concerns
dropping non-Parcelable spans, not introduction of the method. The method is
therefore compatible with this project's minimum API 30. Do not add a false
API-31 guard or suppress lint. Add a source note and retain the correct call.
Android 11 physical/emulator execution has not been performed for this change;
the API compatibility conclusion is based on the platform reference and build
API checking, not an invented device PASS.

Disposition: reject the incorrect API-level premise using the platform source;
no functional change to the already approved code. Owner accepted the previous
dispositions and conditional merge after final checks on 2026-12-31.

The next Kilo review of `166cf3c` confirmed **No Issues Found**, explicitly
re-verifying the API-30 introduction and resolving the previous API-31 premise.

## Native Autofill regression follow-up

The first combined eight-test run passed the IME flag checks, but its keyboard
test then found Compose changed the inner view's Autofill importance to YES.
The app's MainActivity already excludes its window root; apply that same root
policy while the standalone wizard is mounted, preserving/restoring its prior
value on disposal. The corrected device test asserts the ancestor exclusion,
not an inner property owned by Compose. The subsequent input/layout suite passed
4/4. The earlier failed run remains recorded, not relabeled PASS.

The literal password-variation constants trigger Wear's remote sign-in password
heuristic. A narrowly scoped `WearPasswordInput` suppression documents that these
are account labels and Base32 setup keys, not a remote login password. No global
lint suppression/baseline is introduced; unrelated existing lint failures remain.
