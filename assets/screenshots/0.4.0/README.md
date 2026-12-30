# Native synthetic UI renders

Source: `WatchDesignDeviceTest` on Samsung SM-L705F, 2026-12-31.
The account PNGs capture the actual shared `WatchAccountCard`, cropped to the
component by Compose's capture API, after scrolling it fully into view.
Round/square refer to controlled layout configuration; the physical watch is round.
The fixture checks density 1/2, text scale 100/130% and 6/8-digit placeholders.
Exports use the 6-digit, 100% case. No vault is opened and no TOTP is generated.

`native-synthetic-progress.png` is a no-storage fixture of the theme, logo,
operation indicator and Lock action. It is not a real transfer/save screenshot.
The displayed operation text cannot be used as evidence of a completed write.
No screenshot of the owner's vault, keyboard history or pairing screen is included.
