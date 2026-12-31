"use strict";

// Review-only UI. No credentials, storage, clipboard, requests, TOTP or vault code.
const views = {
  accounts: { title: "Konta", number: "01 / CODZIENNE UŻYCIE", heading: "Kody na pierwszym planie.", description: "Jedna czytelna karta, duże cyfry i fragment kolejnej pozycji. Lista przewija się wewnątrz ekranu; funkcje dodatkowe nie konkurują z kodem." },
  detail: { title: "Szczegóły kodu", number: "01 / CZYTELNOŚĆ", heading: "Więcej miejsca na jeden kod.", description: "Pełna nazwa konta, sześć lub osiem cyfr i czas ważności. Okrągły ekran dostaje łuk, kwadratowy — spokojny pasek pod kodem." },
  locked: { title: "Odblokowanie", number: "02 / DOSTĘP DO VAULTU", heading: "Znajomy znak. Jasne działanie.", description: "Zatwierdzony logotyp d2FA pojawia się przy wejściu. Jedno pole i jedno główne działanie, bez technicznych szczegółów na pierwszym planie." },
  setup: { title: "Tworzenie vaultu", number: "02 / PIERWSZE URUCHOMIENIE", heading: "Hasło z potwierdzeniem.", description: "Dwa wyraźnie opisane pola i osobne utworzenie vaultu. Makieta nie przyjmuje hasła; pokazuje tylko układ formularza." },
  add: { title: "Dodawanie konta", number: "01 / NOWE KONTO", heading: "Kreator zamiast ściany pól.", description: "Istniejący kierunek formularza krok po kroku: usługa, konto, klucz. Klucz pozostaje zamaskowany; niczego nie zapisujesz w tej makiecie." },
  busy: { title: "Praca vaultu", number: "03 / OCZEKIWANIE", heading: "Widać, że aplikacja pracuje.", description: "Animowany wskaźnik bez procentów i konkretna nazwa operacji. Ręczna blokada pozostaje dostępna; przy zapisie informacja wyjaśnia, że blokada nie cofnie rozpoczętego zapisu." },
  receive: { title: "Odbiór · adres i port", number: "04 / RĘCZNE POŁĄCZENIE", heading: "Jeden krok, jedna decyzja.", description: "Adres i port mają własne kroki. Connect jest jawnym działaniem. Symulowana zgoda na LAN wraca do formularza i wymaga ponownego Connect." },
  permission: { title: "Zgoda na LAN", number: "04 / UPRAWNIENIE", heading: "Uprawnienie nie jest połączeniem.", description: "To ilustracja momentu zgody — rzeczywisty dialog należy do Androida. Po Allow makieta niczego nie łączy automatycznie." },
  pairing: { title: "Parowanie", number: "04 / PAROWANIE", heading: "Spokojnie prowadzi do Desktop.", description: "Kod parowania jest tu zamaskowany. Wskaźnik mówi o oczekiwaniu, a tekst jednoznacznie kieruje do wpisania kodu w Desktop." },
  review: { title: "Zgoda na konta", number: "05 / ŚWIADOMA ZGODA", heading: "Najpierw podgląd. Potem zapis.", description: "Lista zawiera wszystkie metadane przykładowego zestawu, bez sekretów i kodów. Approve pozostaje oddzielone od połączenia i parowania." },
  saved: { title: "Potwierdzony zapis", number: "06 / WYNIK", heading: "Sukces ma jedno znaczenie.", description: "Zielony znacznik i liczby oznaczają potwierdzony zapis. Osobny wariant pokazuje, jak komunikować późniejsze sprzątanie bez podważania wyniku zapisu." },
  cleanup: { title: "Zapis + sprzątanie", number: "06 / DWA NIEZALEŻNE STANY", heading: "Zapisane. Połączenie wymaga uwagi.", description: "Wynik pozostaje zielony. Bursztynowa sekcja dotyczy tylko zamknięcia zasobów; nie proponuje ponownego wysłania kont." },
  unknown: { title: "Wynik nieznany", number: "06 / NIEPEWNY WYNIK", heading: "Nie zgadujemy wyniku zapisu.", description: "Bursztyn i jasny komunikat zamiast fałszywego sukcesu lub informacji o braku zapisu. Najpierw status na Desktop i przegląd kont, bez automatycznego ponowienia." },
  declined: { title: "Odmowa", number: "06 / ODMOWA PRZED ZAPISEM", heading: "Odmowa jest pełnym wynikiem.", description: "Ten stan dotyczy jawnego odrzucenia przed zgodą na zapis. Nie jest używany do anulowania zapisu, który już się rozpoczął." },
  empty: { title: "Pusty vault", number: "01 / PIERWSZE KONTO", heading: "Czytelny początek.", description: "Dwa dostępne sposoby dodania konta: lokalnie albo z Desktop. Bez ozdobników konkurujących z podstawowym działaniem." },
  storage: { title: "Błąd magazynu", number: "06 / OCHRONA DANYCH", heading: "Uwaga bez kasowania danych.", description: "Błąd magazynu prowadzi do ponownego sprawdzenia lub istniejącego odzyskiwania. Makieta nie dodaje przycisku resetu ani pustego vaultu zamiast błędnych danych." },
  recovery: { title: "Pliki odzyskiwania", number: "06 / ODCZYT KOPII", heading: "Kopia ma własne ograniczenia.", description: "Osobne hasło oryginalnego vaultu i jawny tryb tylko do odczytu. Otwarcie przykładowej kopii nie zastępuje głównego magazynu." },
  recoveryPreview: { title: "Kopia · tylko odczyt", number: "06 / TYLKO ODCZYT", heading: "Odczyt nie oznacza przywrócenia.", description: "Wyraźna etykieta kopii i brak dodawania lub odbioru. Oryginalny vault nie zostaje zastąpiony." },
  activation: { title: "Aktywacja v2", number: "04 / ZGODA NA ZMIANĘ FORMATU", heading: "Ważne informacje zostają.", description: "Lżejsza typografia nie usuwa ostrzeżeń o starszych czytnikach, kopii v1, oryginalnym haśle i braku automatycznego powrotu. Długa treść jest przewijana." },
  ambient: { title: "Ekran nieaktywny", number: "01 / WYGASZENIE", heading: "Bez kodów na nieaktywnym ekranie.", description: "Oszczędny, ciemny stan z ukrytymi cyframi. To propozycja wyglądu, nie włączenie nowego trybu always-on ani zmiana polityki sesji." },
};

const state = { view: "accounts", batch: 1, digits: 6, large: false, expiring: false, reduced: false, receiveStep: "address", addStep: 0, permission: false, permissionNotice: false, operation: "unlock", completion: "accounts" };
const operations = {
  unlock: { label: "Unlocking vault…", detail: "This can take a while on your watch.", writes: false },
  create: { label: "Creating your vault…", detail: "Encrypting and saving locally.", writes: true },
  activation: { label: "Preparing transfer storage…", detail: "Keeping the encrypted v1 safety copy.", writes: true },
  incoming: { label: "Checking incoming accounts…", detail: "Preparing the account review.", writes: false },
  save: { label: "Encrypting and saving accounts…", detail: "Keep the watch on this screen.", writes: true },
  account: { label: "Encrypting and saving account…", detail: "Saving to the local vault.", writes: true },
  recovery: { label: "Opening recovery vault…", detail: "Read-only access. Main vault unchanged.", writes: false },
};
const paths = {
  lock: '<rect x="6" y="10" width="12" height="10" rx="3"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/><path d="M12 14v2"/>',
  check: '<path d="m5 12 4 4L19 6"/>',
  arrow: '<path d="M4 12h16m-6-6 6 6-6 6"/>',
  receive: '<rect x="3" y="4" width="18" height="12" rx="2"/><path d="M8 20h8m-4-4v4m0-14v7m-3-3 3 3 3-3"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  alert: '<path d="m12 3 10 18H2L12 3Z"/><path d="M12 9v5m0 3v.2"/>',
  close: '<path d="m6 6 12 12M6 18 18 6"/>',
  shield: '<path d="m12 3 8 3v6c0 5-8 9-8 9s-8-4-8-9V6l8-3Z"/><path d="m8 12 3 3 5-6"/>',
};
const icon = (name) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || paths.shield}</svg>`;
const mark = () => '<span class="brandmark watch-brand" aria-hidden="true"><img src="assets/d2fa-logo.png" alt=""></span>';
const button = (label, action, kind = "primary", symbol = "") => `<button class="${kind}" data-action="${action}">${symbol ? icon(symbol) : ""}<span>${label}</span></button>`;
const actions = (...items) => `<div class="actions">${items.join("")}</div>`;
const glyph = (name, variant = "") => `<div class="glyph ${variant}">${icon(name)}</div>`;
const spinner = () => '<div class="spinner" role="progressbar" aria-label="Operation in progress"></div>';
const demoCode = () => state.digits === 8 ? "1234 5678" : "123 456";
const timer = () => state.expiring ? "4s" : "18s";
const counts = () => state.batch === 50 ? { added: 49, skipped: 1 } : { added: 1, skipped: 0 };

function accountCard(index, readOnly = false) {
  const name = index === 0 ? "Synthetic Mail" : index === 1 ? "Development" : `Lab account ${String(index + 1).padStart(2, "0")}`;
  const account = index === 0 ? "demo@example.invalid" : `synthetic-lab-${String(index + 1).padStart(2, "0")}`;
  const tag = readOnly ? "div" : "button";
  return `<${tag} class="account-card" ${readOnly ? "" : 'data-action="detail"'} aria-label="${readOnly ? "Read-only" : "Open"} ${name}"><span class="account-label"><span class="avatar" aria-hidden="true">${index === 0 ? "@" : "#"}</span><span style="min-width:0"><span class="account-name" style="display:block">${name}</span><span class="account-email" style="display:block">${account}</span></span></span><span class="code-row"><span class="otp">${demoCode()}</span><span class="time-left">${timer()}</span></span><span class="code-track" style="display:block"><i></i></span></${tag}>`;
}

function screen(view, shape, options = {}) {
  const currentOperation = operations[options.operation || state.operation];
  const count = counts();
  switch (view) {
    case "accounts":
      return `<div class="screen-head"><h2>Accounts</h2><span class="count">${state.batch === 50 ? 50 : 2}</span></div>${Array.from({ length: state.batch === 50 ? 50 : 2 }, (_, index) => accountCard(index)).join("")}${actions(button("Add account", "add", "secondary", "plus"), button("Receive from Desktop", "receive", "secondary", "receive"), button("Lock vault", "lock", "quiet", "lock"))}<p class="bottom-note">Static demonstration codes</p>`;
    case "detail":
      return `<p class="kicker">DEMO ACCOUNT</p><p class="detail-issuer" style="margin-top:9px">Synthetic Mail</p><p class="detail-email">demo@example.invalid</p><div class="detail-disc"><svg class="ring" viewBox="0 0 184 112" fill="none" aria-hidden="true"><rect x="3" y="3" width="178" height="106" rx="52" stroke="#1c2a3a" stroke-width="2"/><rect x="3" y="3" width="178" height="106" rx="52" stroke="${state.expiring ? "#f2cc60" : "#58a6ff"}" stroke-width="2.5" pathLength="100" stroke-dasharray="${state.expiring ? 13 : 60} 100" stroke-linecap="round"/></svg><span class="otp">${demoCode()}</span><span class="time-left">Valid for ${timer()}</span><span class="code-track detail-linear"><i></i></span></div><p class="small" style="text-align:center">SHA1 · ${state.digits} digits · 30s</p>${actions(button("All accounts", "accounts", "secondary"))}`;
    case "locked":
      return `<div class="center-stack compact-stack">${mark()}<h2>Unlock vault</h2></div><div class="field" role="textbox" aria-readonly="true" aria-label="Non-editable demo password field"><span><em>Master password</em>••••••••</span>${icon("lock")}</div>${actions(button("Unlock vault", "unlock", "primary", "lock"))}<p class="bottom-note">Your codes. Your control.<br>Password stays on this watch.</p>`;
    case "setup":
      return `<div class="center-stack">${mark()}<h2>Create a vault</h2><p>Choose and confirm your password.</p></div><div class="field"><span><em>Master password · demo</em>••••••••</span></div><div class="field"><span><em>Confirm password · demo</em>••••••••</span></div>${actions(button("Create vault", "create"), button("Back", "locked", "quiet"))}<p class="bottom-note">Fields are illustrative, not editable.</p>`;
    case "add": {
      const step = state.addStep;
      return `<p class="kicker">STEP ${step + 1} OF 3</p><h2 style="margin-top:9px">${["Service name", "Account name", "Setup key"][step]}</h2><p class="help">${["How should this account appear?", "Use a recognizable account label.", "The key stays on this watch."][step]}</p><div class="field"><span><em>Illustrative field</em>${["Synthetic Mail", "demo@example.invalid", "•••• •••• ••••"][step]}</span></div>${actions(button(step === 2 ? "Save account" : "Next", step === 2 ? "save-account" : "add-next"), button("Cancel", "accounts", "secondary"), button("Lock vault", "lock", "quiet"))}`;
    }
    case "busy":
      return `<div class="center-stack compact-busy">${spinner()}<h2 class="busy-heading">${currentOperation.label}</h2><p class="${currentOperation.writes ? "busy-caution" : "small"}">${currentOperation.writes ? "Stopping cannot undo a started write." : currentOperation.detail}</p></div>${actions(button("Lock vault", "lock", "secondary", "lock"), ...(currentOperation.label.includes("accounts") ? [button("Stop transfer", currentOperation.writes ? "unknown" : "accounts", "quiet")] : []))}<p class="bottom-note">${currentOperation.writes ? "Check the save result before retrying." : "Working locally on this watch."}</p>`;
    case "receive":
      return `<div class="center-stack">${glyph("receive")}<h2>Receive from<br>Desktop</h2><p>${state.receiveStep === "address" ? "Enter the Desktop IPv4 address." : "Enter the port shown on Desktop."}</p></div><div class="field" role="textbox" aria-readonly="true" aria-label="Synthetic endpoint, not editable"><span><em>${state.receiveStep === "address" ? "IPv4 address" : "Port"}</em>${state.receiveStep === "address" ? "192.0.2.10" : "54321"}</span><span class="chevron">›</span></div>${state.permissionNotice ? '<p class="notice info">LAN access allowed.<br>Tap Connect to begin.</p>' : ""}${actions(button(state.receiveStep === "address" ? "Next" : "Connect", state.receiveStep === "address" ? "port" : "connect", "primary", "arrow"), button("Cancel", "accounts", "quiet"))}<p class="bottom-note">Manual address · same Wi-Fi</p>`;
    case "permission":
      return `<div class="center-stack">${glyph("shield")}<h2>Local network<br>access</h2><p>Allow the watch to connect to your Desktop on Wi-Fi.</p></div>${actions(button("Allow · demo", "allow"), button("Not now", "receive", "secondary"))}<p class="bottom-note">Illustration only. Android owns the real permission dialog.</p>`;
    case "pairing":
      return `<div class="center-stack">${glyph("receive")}<h2>Enter on Desktop</h2><p>Use the code shown here to pair this session.</p><span class="otp" aria-label="Pairing code hidden in proposal">•••• ••••</span><p class="small">Pairing display masked in this mockup</p>${spinner()}<p class="small">Waiting for Desktop…</p></div>${actions(button("Stop transfer", "accounts", "secondary"), button("Lock vault", "lock", "quiet"))}`;
    case "review": {
      const items = Array.from({ length: state.batch }, (_, index) => {
        const skip = state.batch === 50 && index === 0;
        return `<div class="review-item"><b>Synthetic <span class="${skip ? "will-skip" : "will-add"}">${skip ? "Already here" : "+ New"}</span></b><span class="small">synthetic-lab-${String(index + 1).padStart(2, "0")}</span><span class="small">${["SHA1", "SHA256", "SHA512"][index % 3]} · ${index % 2 ? 8 : 6} digits · ${index % 2 ? 45 : 30}s</span></div>`;
      }).join("");
      return `<h2>Review transfer</h2><p class="review-summary"><strong>${count.added} to add</strong> · ${count.skipped} already here</p>${items}${actions(button("Approve transfer", "approve", "primary", "check"), button("Decline", "declined", "secondary"), button("Lock vault", "lock", "quiet"))}<p class="bottom-note">Review every account and its settings. Connecting and pairing never approve accounts.</p>`;
    }
    case "saved":
    case "cleanup":
      return `<div class="center-stack compact-result">${glyph("check", "success")}<h2>Transfer saved</h2>${view === "cleanup" ? `<p>${count.added} added · ${count.skipped} already here</p>` : `<p class="saved-count">${count.added} <span>added</span></p><p class="small">${count.skipped} already on this watch</p>`}</div>${view === "cleanup" ? '<p class="notice cleanup"><strong>Save confirmed.</strong><br>Connection cleanup pending.<br>Do not send again.</p>' : ""}${actions(...(view === "cleanup" ? [button("Finish cleanup", "saved", "secondary")] : []), button("View accounts", "accounts", view === "cleanup" ? "quiet" : "primary", "check"))}`;
    case "unknown":
      return `<div class="center-stack compact-result">${glyph("alert", "warning")}<h2>Save result<br>unknown</h2><p>Some accounts may already be saved.</p></div>${actions(button("Review accounts", "accounts", "secondary"))}<p class="notice">Check the saved status on Desktop before any retry.</p>${actions(button("Close", "accounts", "quiet"))}`;
    case "declined":
      return `<div class="center-stack">${glyph("close")}<h2>Transfer declined</h2><p>No accounts were saved by this declined offer.</p></div>${actions(button("Back to accounts", "accounts", "secondary"))}`;
    case "empty":
      return `<div class="center-stack">${mark()}<h2>Your first account</h2><p>Add an account locally or receive a selection from Desktop.</p></div>${actions(button("Add account", "add", "primary", "plus"), button("Receive", "receive", "secondary", "receive"), button("Lock vault", "lock", "quiet"))}`;
    case "storage":
      return `<div class="center-stack">${glyph("alert", "failure")}<h2>Vault needs<br>attention</h2><p>Existing data has not been replaced.</p></div>${actions(button("Retry storage check", "locked", "secondary"), button("Recovery files", "recovery", "quiet"))}<p class="bottom-note">No automatic reset or overwrite.</p>`;
    case "recovery":
      return `<h2>Recovery files</h2><p class="notice">A copy can lack later additions. It needs its original password.</p><div class="field"><span><em>Illustrative encrypted copy</em>vault-v1.d2fa</span></div><div class="field"><span><em>Original password · demo</em>••••••••</span></div>${actions(button("Open read-only", "recover", "secondary"), button("Back", "storage", "quiet"))}`;
    case "recoveryPreview":
      return `<p class="kicker" style="color:var(--amber)">READ-ONLY COPY</p><h2 style="margin:8px 0 12px">Recovered view</h2>${accountCard(0, true)}<p class="small">Main vault unchanged. Adding and receiving are unavailable here.</p>${actions(button("Close recovery", "storage", "secondary"))}`;
    case "activation":
      return `<h2>Enable Watch v2</h2><p class="help">Prepare this vault for selected-account transfer.</p><div class="separator"></div><p>Older Watch and Desktop apps cannot open the new main file.</p><p class="help">An encrypted v1 safety copy stays on this watch. It requires the original password and lacks accounts added later.</p><p class="notice">Returning to that copy loses later changes. No automatic rollback or synchronized backup.</p><p class="help">Android backup or a new watch does not recover the copy. Clearing app data or uninstalling can delete it.</p><p class="help">This does not start receiving or approve accounts.</p>${actions(button("Enable Watch v2", "activate"), button("Keep Watch v1", "accounts", "secondary"), button("Lock vault", "lock", "quiet"))}`;
    case "ambient":
      return `<div class="center-stack ambient">${mark()}<div class="ambient-dashes" aria-label="Codes hidden">— — —</div><h2>Codes paused</h2><p>Return to the app to continue.</p></div>`;
    default: return "";
  }
}

function device(view, shape, options = {}) {
  const classes = ["watch", shape, state.digits === 8 ? "digits-eight" : "", state.large ? "large-type" : "", state.expiring ? "expiring" : ""].filter(Boolean).join(" ");
  const shapeLabel = shape === "round" ? "Okrągły" : "Kwadratowy";
  return `<figure class="device-study"><div class="case ${shape}"><div class="face-frame"><section class="${classes}" data-state="${view}" aria-label="${shapeLabel}: ${views[view].title}"><span class="time" aria-hidden="true">10:09</span><div class="watch-scroll" tabindex="0" aria-label="Przewijany ekran: ${views[view].title}">${screen(view, shape, options)}</div><i class="scroll-cue" aria-hidden="true"></i></section></div></div><figcaption class="device-caption">${options.gallery ? `<strong>${views[view].title}</strong>` : `<span>${shapeLabel}</span>`}<small>${options.gallery ? shapeLabel : "240 × 240 · skala demonstracji 120%"}</small></figcaption></figure>`;
}

function updateScrollCues() {
  document.querySelectorAll(".watch-scroll").forEach((panel) => {
    const cue = panel.parentElement.querySelector(".scroll-cue");
    cue.hidden = panel.scrollHeight <= panel.clientHeight + 1;
  });
}

function render() {
  const view = views[state.view];
  document.getElementById("comparison").innerHTML = device(state.view, "round") + device(state.view, "square");
  document.getElementById("screen-title").textContent = view.heading;
  document.getElementById("screen-description").textContent = view.description;
  document.getElementById("screen-number").textContent = view.number;
  document.getElementById("screen-select").value = state.view;
  document.querySelectorAll("[data-view]").forEach((el) => el.setAttribute("aria-pressed", String(el.dataset.view === state.view)));
  document.getElementById("complete-demo").hidden = !["busy", "pairing"].includes(state.view);
  document.body.classList.toggle("reduced-motion", state.reduced);
  requestAnimationFrame(updateScrollCues);
}

function selectView(view) {
  if (!Object.hasOwn(views, view)) return;
  state.view = view;
  if (view === "busy") { state.operation = "unlock"; state.completion = "accounts"; }
  if (view === "receive") { state.receiveStep = "address"; state.permissionNotice = false; }
  if (view === "add") state.addStep = 0;
  render();
}

document.getElementById("screen-select").innerHTML = Object.entries(views).map(([id, view]) => `<option value="${id}">${view.title}</option>`).join("");
document.querySelectorAll("[data-view]").forEach((el) => el.addEventListener("click", () => selectView(el.dataset.view)));
document.getElementById("screen-select").addEventListener("change", (event) => selectView(event.target.value));
document.getElementById("batch-select").addEventListener("change", (event) => { state.batch = event.target.value === "50" ? 50 : 1; render(); });
document.getElementById("digits-select").addEventListener("change", (event) => { state.digits = event.target.value === "8" ? 8 : 6; render(); });
for (const [id, key] of [["large-type", "large"], ["expiring", "expiring"], ["reduce-motion", "reduced"]]) {
  document.getElementById(id).addEventListener("change", (event) => { state[key] = event.target.checked; render(); });
}
document.getElementById("complete-demo").addEventListener("click", () => {
  if (state.view === "pairing") { state.operation = "incoming"; state.completion = "review"; state.view = "busy"; }
  else state.view = state.completion;
  render();
});

document.getElementById("comparison").addEventListener("click", (event) => {
  const target = event.target.closest("[data-action]");
  if (!target) return;
  const action = target.dataset.action;
  if (["unlock", "create", "approve", "activate", "save-account", "recover"].includes(action)) {
    state.operation = { unlock: "unlock", create: "create", approve: "save", activate: "activation", "save-account": "account", recover: "recovery" }[action];
    state.completion = action === "approve" ? "saved" : action === "recover" ? "recoveryPreview" : "accounts";
    state.view = "busy";
  } else if (action === "add-next") state.addStep = Math.min(2, state.addStep + 1);
  else if (action === "port") state.receiveStep = "port";
  else if (action === "connect") { state.permissionNotice = false; state.view = state.permission ? "pairing" : "permission"; }
  else if (action === "allow") { state.permission = true; state.permissionNotice = true; state.receiveStep = "port"; state.view = "receive"; }
  else if (action === "lock") state.view = "locked";
  else if (Object.hasOwn(views, action)) { selectView(action); return; }
  render();
});

const params = new URLSearchParams(location.search);
if (Object.hasOwn(views, params.get("view"))) state.view = params.get("view");
if (params.get("batch") === "50") { state.batch = 50; document.getElementById("batch-select").value = "50"; }
if (params.has("board")) {
  document.body.classList.add("board-mode", "reduced-motion");
  document.getElementById("interactive").hidden = true;
  document.getElementById("gallery").hidden = false;
  document.querySelector(".board-link").href = "index.html";
  document.querySelector(".board-link").textContent = "Otwórz klikalną makietę ↗";
  document.getElementById("gallery").innerHTML = ["locked", "accounts", "busy", "review", "saved", "unknown"]
    .map((view) => device(view, "round", { gallery: true, operation: "save" }) + device(view, "square", { gallery: true, operation: "save" })).join("");
  requestAnimationFrame(updateScrollCues);
} else render();
