/* Optional local review tool; no installation/deployment and no use of a personal browser profile. */
const fs = require('node:fs');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { chromium } = require(process.env.D2FA_DESIGN_PLAYWRIGHT || 'playwright');

(async () => {
  const root = __dirname;
  const url = pathToFileURL(path.join(root, 'index.html')).href;
  const browser = await chromium.launch({
    executablePath: process.env.D2FA_DESIGN_BROWSER || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
    headless: true,
  });
  const context = await browser.newContext({ viewport: { width: 1440, height: 1100 }, reducedMotion: 'reduce' });
  const page = await context.newPage();
  const errors = [];
  const externalRequests = [];
  page.on('pageerror', (error) => errors.push(error.message));
  await context.route('**/*', (route) => {
    const requestUrl = route.request().url();
    if (requestUrl.startsWith('file:') || requestUrl.startsWith('data:')) return route.continue();
    externalRequests.push(requestUrl);
    return route.abort();
  });
  const findings = [];
  const scenarios = [];
  await page.goto(url, { waitUntil: 'load' });
  await page.locator('.watch').first().waitFor();
  await page.evaluate(() => Promise.all([...document.images].map((image) => image.decode())));
  await page.screenshot({ path: path.join(root, 'overview.png'), fullPage: true });
  const states = await page.locator('#screen-select option').evaluateAll((options) => options.map((option) => option.value));
  for (const large of [false, true]) {
    await page.locator('#large-type').setChecked(large);
    for (const digits of ['6', '8']) {
    await page.locator('#digits-select').selectOption(digits);
    for (const view of states) {
      await page.locator('#screen-select').selectOption(view);
      const measure = await page.evaluate(() => ({
        horizontalPageOverflow: document.documentElement.scrollWidth > innerWidth,
        badImages: [...document.images].filter((image) => !image.complete || !image.naturalWidth).length,
        watchOverflow: [...document.querySelectorAll('#comparison .watch-scroll')].map((panel) => ({
          shape: panel.parentElement.classList.contains('round') ? 'round' : 'square',
          overflow: panel.scrollWidth > panel.clientWidth + 1,
        })),
        smallTargets: [...document.querySelectorAll('#comparison .watch button')].filter((button) => button.offsetHeight < 48 || button.offsetWidth < 48).length,
      }));
      scenarios.push({ view, large, digits, ...measure });
      if (measure.horizontalPageOverflow || measure.badImages || measure.smallTargets || measure.watchOverflow.some((watch) => watch.overflow)) findings.push({ view, large, digits, ...measure });
    }
    }
  }
  // Exercise actual proposal navigation, including the deliberate fresh Connect boundary.
  await page.locator('#large-type').uncheck();
  await page.locator('#screen-select').selectOption('receive');
  const round = page.locator('#comparison .watch.round');
  await round.locator('[data-action="port"]').click();
  await round.locator('[data-action="connect"]').click();
  if (await round.getAttribute('data-state') !== 'permission') findings.push('Permission illustration missing');
  await round.locator('[data-action="allow"]').click();
  if (await round.getAttribute('data-state') !== 'receive') findings.push('Permission improperly advances to pairing');
  await round.locator('[data-action="connect"]').click();
  if (await round.getAttribute('data-state') !== 'pairing') findings.push('Explicit reconnect missing');

  await page.locator('#screen-select').selectOption('review');
  await page.locator('#batch-select').selectOption('50');
  const items = await page.locator('#comparison .watch.round .review-item').count();
  if (items !== 50) findings.push({ missingReviewItems: items });
  await page.locator('#screen-select').selectOption('cleanup');
  await page.screenshot({ path: path.join(root, 'saved-with-cleanup.png'), fullPage: true });
  await page.goto(url + '?board=1', { waitUntil: 'load' });
  await page.evaluate(() => Promise.all([...document.images].map((image) => image.decode())));
  await page.screenshot({ path: path.join(root, 'screen-board.png'), fullPage: true });
  await page.pdf({ path: path.join(root, 'screen-board.pdf'), width: '1440px', height: '1340px', printBackground: true, margin: { top: '12px', bottom: '12px', left: '12px', right: '12px' } });
  for (const width of [930, 390, 320]) {
    await page.setViewportSize({ width, height: 1000 });
    await page.goto(url, { waitUntil: 'load' });
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth > innerWidth);
    if (overflow) findings.push({ pageOverflowAtWidth: width });
    if (width === 390) await page.screenshot({ path: path.join(root, 'mobile-review.png'), fullPage: true });
  }
  fs.writeFileSync(path.join(root, 'review-checks.json'), JSON.stringify({
    kind: 'HTML prototype checks only; not Wear OS/device acceptance',
    states: states.length,
    renderedCombinations: scenarios.length * 2,
    scenarios, findings, scriptErrors: errors, attemptedExternalRequests: externalRequests,
    reviewItemsIn50Batch: items,
  }, null, 2) + '\n');
  console.log(JSON.stringify({ states: states.length, renderedCombinations: scenarios.length * 2, findings, scriptErrors: errors, attemptedExternalRequests: externalRequests.length, reviewItemsIn50Batch: items }));
  await browser.close();
  if (findings.length || errors.length || externalRequests.length) process.exitCode = 1;
})().catch((error) => { console.error(error.message); process.exitCode = 1; });
