# Manual Desktop address form (#109)

This component supplies the manual-address alternative in the accepted v0.3
profile. The [receiverDebug route](manual-receive-v1.md) now connects it to the
guarded controller; ordinary builds expose no receive entry.

One field is shown per step: the exact numeric IPv4 address shown on Desktop,
then the explicit TCP port assigned to its transfer server. There is no assumed
default port. Next/IME Next validates the address and changes fields; IME Done
only hides the keyboard. Only a separate Connect tap can emit a validated
TransferSocketEndpoint callback. The address uses a URI keyboard hint (for
literal periods) without autocorrection; this does not accept a URL or hostname.
The component performs no DNS lookup, discovery, network
request, socket operation, native initialization, migration or account approval.

Validation reuses TransferSocketEndpoint.parse. IPv6, hostnames, URLs, whitespace,
noncanonical IPv4, unspecified/multicast and limited-broadcast (255.255.255.255)
targets and invalid ports are
rejected according to that existing parser. The port is 1–5 ASCII decimal digits
with numeric value 1–65535. Neither RFC 1918 membership nor an address is evidence
of peer identity. Input limits are 15 host characters and five port characters;
an overlong edit clears that field with a fixed error rather than truncating it
into a potentially different valid target. No networking policy is relaxed.

The draft uses remember, not rememberSaveable, and its diagnostic rendering is
redacted. Errors are fixed text without the entered address. Back on the port
step returns to the address; Back on the first step cancels. Cancel and Lock
remain available while busy; fields, edit navigation and Connect are disabled.
The busy flag is presentation state, not an ownership or authorization boundary.

## Required caller integration

- Pass the current MainActivity userAction/session-token wrapper as act for all
  edits, buttons, Back and IME actions. Remove the component on Lock, disposal,
  session replacement or loss of local authority; do not restore the draft or
  reconnect on composition/recreation.
- Bind onConnect to the exact current screen/session and recheck writable v2,
  no read-only recovery, operation/cleanup/reservation state and local deadlines.
  Synchronously mark the accepted attempt pending and reject duplicate/stale
  callbacks. A disabled button alone does not provide these guarantees.
- Handle foreground platform permissions before controller startup. Use the
  existing root reservation and explicit Wi-Fi-bound controller, without a
  phone/LTE/default-route fallback. Only deliberate manual selection passes
  expectedSid=null; discovery failure must not silently become manual selection.
- Cancellation/Lock must invalidate the receive attempt before joined cleanup;
  retained failed resources remain under their existing process owner. Connecting
  never substitutes for the separate Watch account review/approval.

The component itself performs no networking. Its integration adds no ordinary
manifest permission, wire/crypto/vault format change or Desktop update. No migration is required. Ordinary
builds remain offline. Wi-Fi/NSD/permission and full paired T0–T12 acceptance are
still required before receiver readiness.
