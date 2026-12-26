# How much memory does one script Chrome use?

Research for [#400](https://github.com/Cereal-Automation/desktop-client/issues/400), measured 26 December 2026.
Labels: **measured** (on one Mac, below), **cited** (someone else's figure), **estimated** (our reasoning).

## Answer

**Recommended budget: 0.75–1.25 GB per open Chrome, 1 GB if one number is needed.** It is a budget for a windowed Chrome
that stays on one heavy shop page. The outer cases:

| Kind of Chrome | Budget | Basis |
|---|---|---|
| Headless, one heavy shop page | 0.5–0.75 GB | measured on macOS |
| Windowed, one heavy shop page | 0.75–1.25 GB | measured on macOS (0.65–1.02 GB), plus margin |
| One Chrome that visits many shop pages in the same tab (AI browser agent) | 1.75–2.5 GB | measured on macOS (1.7–2.25 GB after 7 pages) |
| Windows and Linux | the same ranges, less certain | estimated; not measured |

- An empty Chrome is about 0.2 GB; the page decides the rest.
- Windowed costs far more than headless on this Retina Mac: +300 MB on both shop pages. kdriver and the Dior monitor default to windowed.
- The Dior monitor's lean arguments save little: 4–5% headless, about 18% windowed (2 runs).
- Visiting page after page is the largest risk. The cause is Chrome's back/forward cache: with it off, the same tour stayed at 0.5–0.76 GB.
- Memory adds up linearly: six Chromes used six times as much as one.
- A start takes about 0.3 s and a stop about 0.1 s. A shop page costs 4–8 CPU-seconds, so CPU, not starting itself, is what makes several at once slow.

The limit formula is not decided here (#403).

## What was measured

- MacBook Pro `Mac16,8`, Apple M4 Pro (12 cores, 8 of them performance), 24 GB, Retina display, macOS 26.6.2, Google Chrome 159.0.8154.113.
- The Mac was in use: load average 5–18, about 11.5 GB already swapped, 35–62% memory free. Footprint includes
  compressed and swapped memory, so it should hold up. **RSS and all times are less reliable**, and times are probably pessimistic.
- Each Chrome was fresh: own temporary profile, no proxy, no login, one tab, started from the binary with kdriver's flags, driven over DevTools.
- "Footprint" is the `Summary Footprint` of macOS's `footprint` tool over the whole process tree, which counts memory shared inside the tree
  once. On Mac, Chromium builds its own private footprint from the same kernel figure, `phys_footprint` ([source][calc]).
  RSS is shown only for comparison; its sum was usually 1.3 to 4.3 times the footprint, and lower once memory was swapped out.
- Single measurements were taken 8 s (headless) or 6 s (windowed) after the page finished loading; up to four Chromes were open at the time.
  The scaling table shows that neighbours don't change the footprint.

### Flags

kdriver's defaults are the same in 0.5.11, 0.6.1, 0.7.2 and our fork `cereal-driver` at `2f4d324` ([Config.kt][kdriver]); the script below lists them.
kdriver adds `--headless=new` only when asked. Argument sets:

- `std`: kdriver's defaults only.
- `lean`: plus `LEAN_CHROME_ARGS` from the Dior monitor (`Script-Private` at `7c92330`, `ChromeDiorPage.kt`).
- `agent`: plus the arguments in the AI browser agent's `Browser.kt` (`Script-AI-Browser-Agent` at `f21573a7`): a 1366x1000 window, and a
  `--disable-features` that replaces kdriver's, so site isolation is on again. Its consent script was not injected.

### Pages

`blank` is about:blank, `light` is example.com, `wiki` is a long Wikipedia article. Heavy shop pages: a Nike and an Allbirds product list,
the MediaMarkt home page, and in the tours an IKEA product list.

**Dior itself was not measured.** Headless, dior.com answered "Page unavailable"; H&M and Uniqlo answered "Access Denied", Decathlon showed a bot check,
and Zalando, Coolblue and bol.com showed little or no content. None of these were worked around. The lean arguments were measured on Nike, Allbirds and MediaMarkt instead.

## Results

### One Chrome

| Mode | Arguments | Page | Footprint MB (each run) | Median | RSS sum MB | Processes | Start ms | Load ms | Stop ms | CPU s |
|---|---|---|---|---|---|---|---|---|---|---|
| headless | std | blank | 207, 204, 205 | 205 | 719–769 | 10 | 254–377 | 45–53 | 74–107 | 1.4–1.6 |
| headless | std | light | 214, 218, 213 | 214 | 736–789 | 10 | 264–386 | 117–241 | 68–96 | 1.5–1.7 |
| headless | std | wiki | 266, 269, 264 | 266 | 752–868 | 10 | 292–475 | 197–259 | 77–273 | 2–2.1 |
| headless | std | nike | 501, 517, 502 | 502 | 1035–1309 | 13 | 283–319 | 2866–3163 | 89–141 | 4.8–5.1 |
| headless | lean | blank | 192, 195, 199 | 195 | 668–728 | 9 | 252–296 | 41–59 | 70–98 | 1.6–1.8 |
| headless | lean | nike | 486, 476, 477 | 477 | 974–1159 | 12 | 248–315 | 3838–7518 | 71–119 | 5–5.6 |
| headless | std | allbirds | 729, 727, 693 | 727 | 1138–1226 | 11 | 252–367 | 866–1771 | 87–95 | 5.9–6.6 |
| headless | lean | allbirds | 697, 698, 788 | 698 | 1148–1153 | 10 | 249–467 | 1325–1480 | 87–100 | 5.9–6.4 |
| headless | agent | nike | 581, 569, 571 | 571 | 1020–1228 | 13 | 297–325 | 3051–3151 | 76–172 | 5.2–5.6 |
| headless | std | mediamarkt | 489, 488, 495 | 489 | 1054–1236 | 13 | 260–304 | 724–800 | 100–115 | 4.2–4.7 |
| headless | agent | blank | 196, 197, 207 | 197 | 691–780 | 10 | 323–539 | 56–122 | 75–90 | 1.4–1.5 |
| headless | lean | mediamarkt | 469, 471, 483 | 471 | 1004–1286 | 12 | 391–678 | 786–1120 | 93–141 | 4.2–4.4 |
| windowed | std | blank | 236, 235 | 236 | 722–794 | 10 | 305–310 | 51–198 | 78–96 | 1.8 |
| windowed | std | nike | 785, 861 | 823 | 1233–1310 | 13 | 338–349 | 2898–3121 | 96–98 | 6–6.4 |
| windowed | std | allbirds | 1007, 1023 | 1015 | 1330–1438 | 11 | 314–340 | 1780–1839 | 73–92 | 8.2–8.4 |
| windowed | lean | nike | 647, 704 | 676 | 1251–1280 | 12 | 327–375 | 2609–3091 | 105–112 | 5.2–5.3 |

By process type, MB, median of the runs:

| Mode | Arguments | Page | Browser | GPU | Utility | Renderers |
|---|---|---|---|---|---|---|
| headless | std | blank | 62 | 30 | 17 | 101 |
| headless | std | light | 59 | 33 | 19 | 107 |
| headless | std | wiki | 63 | 36 | 21 | 150 |
| headless | std | nike | 72 | 69 | 42 | 329 |
| headless | lean | blank | 59 | 31 | 16 | 92 |
| headless | lean | nike | 72 | 59 | 44 | 311 |
| headless | std | allbirds | 70 | 208 | 27 | 429 |
| headless | lean | allbirds | 62 | 206 | 24 | 412 |
| headless | agent | nike | 73 | 106 | 42 | 354 |
| headless | std | mediamarkt | 68 | 53 | 40 | 335 |
| headless | agent | blank | 54 | 30 | 15 | 101 |
| headless | lean | mediamarkt | 69 | 56 | 40 | 316 |
| windowed | std | blank | 66 | 37 | 19 | 117 |
| windowed | std | nike | 78 | 298 | 46 | 407 |
| windowed | std | allbirds | 72 | 410 | 28 | 536 |
| windowed | lean | nike | 72 | 216 | 47 | 344 |
- Three runs each headless, two windowed (to keep windows from disturbing the user). Load = until `document.readyState` is `complete`.
- Windowed Chromes were asked to open off-screen (`--window-position=5000,5000`); where macOS really put them was not checked.
- Why windowed costs more: the difference is mostly in the GPU process (Nike 69 → 298 MB) and the renderers. A larger window and Retina's
  double resolution are the likely reasons (estimated; not separated). Headless `agent`, with a larger window, was also higher than headless `std` (571 against 502 MB).
- The lean arguments remove one renderer process. Turning images off saved little here; the image tags stay in the page, and script and layout memory remain.

### Several at once (headless, `std`)

| Page | Chromes | Total MB | Each MB | RSS sum MB | All up ms | All loaded ms | All stopped ms | Free memory % before / during |
|---|---|---|---|---|---|---|---|---|
| blank | 1 | 203 | 203 | 870 | 287 | 330 | 124 | 51 / 52 |
| blank | 3 | 615 | 207, 206, 202 | 2614 | 508 | 746 | 274 | 53 / 53 |
| blank | 6 | 1239 | 205, 206, 207, 207, 209, 205 | 4866 | 1123 | 1451 | 524 | 56 / 50 |
| blank | 1 | 205 | 205 | 872 | 273 | 313 | 138 | 50 / 51 |
| blank | 3 | 612 | 205, 204, 203 | 2613 | 536 | 702 | 280 | 51 / 55 |
| blank | 6 | 1234 | 209, 204, 209, 204, 204, 204 | 4926 | 1029 | 1355 | 473 | 57 / 52 |
| nike | 1 | 519 | 519 | 1421 | 254 | 4247 | 138 | 53 / 57 |
| nike | 2 | 1013 | 509, 504 | 2458 | 395 | 3488 | 273 | 57 / 56 |
| nike | 4 | 2035 | 501, 502, 519, 513 | 5180 | 830 | 5802 | 712 | 56 / 48 |
| nike | 6 | 3114 | 521, 520, 506, 494, 539, 534 | 6034 | 1464 | 6221 | 979 | 50 / 44 |
| nike | 1 | 525 | 525 | 1445 | 344 | 11856 | 162 | 50 / 54 |
| nike | 2 | 998 | 505, 493 | 2441 | 395 | 3799 | 898 | 53 / 47 |
| nike | 4 | 2031 | 517, 516, 499, 499 | 4341 | 988 | 5482 | 684 | 48 / 43 |
| nike | 6 | 3036 | 507, 496, 503, 506, 515, 509 | 6437 | 1400 | 7490 | 911 | 45 / 41 |
- Measured up to 6. Beyond that, extrapolate linearly (estimated): 10 headless shop Chromes ≈ 5 GB, 10 windowed ≈ 8–10 GB.
  This holds only while memory lasts; behaviour under real memory shortage was not tested.
- CPU, from a separate run, summed over all Chromes until the last page had loaded:

| Page | Chromes | All up ms | All loaded ms | CPU-seconds in total |
|---|---|---|---|---|
| blank | 1 | 296 | 364 | 0.9 |
| blank | 3 | 818 | 1007 | 3.8 |
| blank | 6 | 1501 | 1798 | 8.5 |
| nike | 1 | 442 | 4305 | 4.0 |
| nike | 3 | 634 | 3956 | 13.4 |
| nike | 6 | 1969 | 13244 | 35.9 |

- Six Nike pages together took 6–13 s to load, against about 3–4 s for one (one single run took 11.9 s; network time is included).
- **Starting needs more for a moment.** Right after loading, a blank Chrome held 389–408 MB, about double its settled 205 MB; a single Nike page held 708 MB
  against about 500 MB. Starting many at once therefore needs roughly 200 MB extra each for a few seconds.

### Staying open

The same Nike page loaded again and again in one tab, 6 s apart, footprint in MB:

| Arguments | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|---|---|---|---|---|---|---|---|
| headless `std` | 497 | 597 | 659 | 607 | 601 | 598 | 582 | 569 |
| headless `lean` | 487 | 582 | 630 | 594 | 594 | 604 | | |

It rises about 100–150 MB and then levels off. This covers under two minutes, not hours.

Different pages in one tab with the `agent` arguments, measured 5 s after each load, footprint in MB:

| # | Page | Headless, run 1 | Headless, run 2 | Windowed | Headless, back/forward cache off |
|---|---|---|---|---|---|
| 1 | wiki | 298 | 287 | 381 | 286 |
| 2 | nike | 671 | 690 | 964 | 598 |
| 3 | ikea | 912 | 918 | 1163 | 592 |
| 4 | allbirds | 1411 | 1295 | 1803 | 762 |
| 5 | mediamarkt | 1375 | 1337 | 1731 | 496 |
| 6 | nike | 1618 | 1639 | 2128 | 560 |
| 7 | allbirds | 1730 | 1761 | 2251 | 746 |
- Without `BackForwardCache` in `--disable-features` Chrome keeps earlier pages alive. An entry is "a snapshot of the entire page in memory"
  ([web.dev][bfcache]). Turning it off cut the end of the tour from about 1,750 to 746 MB.
- The footprint was still rising at page 7, so 2.25 GB is not a proven maximum. How long Chrome keeps the pages when idle was not measured.
- The windowed and cache-off tours ran once each.

## Windows and Linux: not measured

- **Linux (cited):** Chrome 156 on Ubuntu 26.04, `--headless=new`, fresh profile: 382–388 MB idle, and a peak of 611 MB working through 50 simple pages with
  one worker. Launch until DevTools answered: 169–266 ms ([computingforgeeks][linux]). This is a blog, not a primary source, but it publishes its method. The metric is PSS, which
  includes a share of Chrome's own program files; macOS footprint leaves those out. So 385 MB against our 205 MB is not a like-for-like difference.
- **Windows (cited):** no trustworthy figure for one fresh Chrome was found. The closest is 1,516 MB for Chrome 134 on Windows 10 with 16 GB RAM, with several
  notebookcheck.net pages and a YouTube page open, added up in Task Manager ([Notebookcheck][nbc]). That is several pages, not one.
- **Metrics differ per system (primary):** Chromium's private footprint is `phys_footprint` on Mac, anonymous RSS plus swap on Linux, and
  committed private memory on Windows ([calculation][calc], [Windows source][win], [`PrivateUsage`][ms]). Windows commits memory when it is allocated, before
  it is used ([Chromium][concepts]). Chromium developers put the excess at 0–20 MB per renderer and at least 50 MB for the GPU process
  in 2017 ([chromium-dev][dev]).
- **Graphics memory (primary):** Chromium trusts this figure to include all graphics memory only on Apple silicon; on Windows it is partly or fully counted, on Linux not at all
  ([Chromium][gfx]). With a separate graphics card, part of it doesn't use the computer's RAM.
- **Estimated:** with 6–7 renderers, Windows commit would be about 100–200 MB per Chrome above our figures, while a
  non-Retina screen should lower the windowed ones. These pull in opposite directions, so the same 0.75–1.25 GB is kept. **Check it on a real Windows machine before relying on it.**
- For scale: Chromium itself assumes 85 MB per tab when it derives its renderer limit from half the installed RAM ([source][limit]). That is far below these shop pages.

## Not measured

- Windows, Linux, Intel Macs, non-Retina screens.
- dior.com, and any page behind a bot check or login.
- Windowed Chromes at scale (only up to four open together), and more than six Chromes at all.
- Hours of running, scrolling, video, checkout, several tabs, proxies, extensions, or profiles with history (QueueBoost and the agent reuse a profile).
- The script's own Java memory, kdriver's DevTools traffic, and the agent's consent script.
- What happens when memory runs out.

## Reproduce

Node 22 or newer, no packages. The script touches only processes that belong to its own temporary profiles, and removes those afterwards.

```bash
H="headless:std:blank headless:std:light headless:std:wiki headless:std:nike headless:lean:blank headless:lean:nike headless:std:allbirds headless:lean:allbirds headless:agent:nike headless:std:mediamarkt headless:agent:blank headless:lean:mediamarkt"
node measure.mjs single 8 $H $H $H                       # in zsh: ${=H}
W="headed:std:blank headed:std:nike headed:std:allbirds headed:lean:nike"
node measure.mjs single 6 $W $W                          # opens windows
node measure.mjs scale 6 headless:std:blank 1 3 6 1 3 6
node measure.mjs scale 6 headless:std:nike 1 2 4 6 1 2 4 6
node measure.mjs scale 0 headless:std:blank 1 3 6        # CPU, and memory right after loading
node measure.mjs scale 0 headless:std:nike 1 3 6
node measure.mjs grow 6 headless:std nike nike nike nike nike nike nike nike
node measure.mjs grow 5 headless:lean nike nike nike nike nike nike
TOUR="wiki nike https://www.ikea.com/nl/nl/cat/banken-fu003/ allbirds mediamarkt nike allbirds"
node measure.mjs grow 5 headless:agent $TOUR             # also headed:agent and headless:agentnobf
```

The scaling tables with settling time ran on a version of the script that differed only in how it read CPU time; the CPU table comes from the version below.

<details><summary>measure.mjs</summary>

```js
// Measures script-style Chromes on macOS. Usage: node measure.mjs <command> ... (see the bottom).
import { spawn, execFileSync } from 'node:child_process'
import { mkdtempSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const KDRIVER = ['--remote-allow-origins=*', '--no-first-run', '--no-service-autorun', '--no-default-browser-check',
  '--homepage=about:blank', '--no-pings', '--password-store=basic', '--disable-infobars', '--disable-breakpad',
  '--disable-component-update', '--disable-backgrounding-occluded-windows', '--disable-renderer-backgrounding',
  '--disable-background-networking', '--disable-dev-shm-usage',
  '--disable-features=IsolateOrigins,DisableLoadExtensionCommandLineSwitch,site-per-process',
  '--disable-session-crashed-bubble', '--disable-search-engine-choice-screen']
const EXTRA = {
  std: [],
  lean: ['--blink-settings=imagesEnabled=false', '--autoplay-policy=user-gesture-required', '--mute-audio',
    '--renderer-process-limit=2', '--disable-extensions'],
  agent: ['--remote-allow-origins=http://cereal-agent.invalid', '--disable-features=DisableLoadExtensionCommandLineSwitch',
    '--window-size=1366,1000'],
}
EXTRA.agentnobf = EXTRA.agent.map((x) => x.replace('--disable-features=', '--disable-features=BackForwardCache,'))
const PAGES = {
  blank: 'about:blank', light: 'https://example.com/', wiki: 'https://en.wikipedia.org/wiki/Web_browser',
  nike: 'https://www.nike.com/w/mens-shoes-nik1zy7ok', allbirds: 'https://www.allbirds.com/collections/mens',
  mediamarkt: 'https://www.mediamarkt.nl/',
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const sh = (c, a) => { try { return execFileSync(c, a, { encoding: 'utf8', maxBuffer: 1e8, stdio: ['ignore', 'pipe', 'ignore'] }) } catch (e) { return e.stdout ?? '' } }
const freePct = () => +(/free percentage: (\d+)/.exec(sh('memory_pressure', ['-Q']))?.[1] ?? NaN)
const open = new Set()
let nextPort = 19300 + Math.floor(Math.random() * 500)

function cdp(url) {
  return new Promise((ok, fail) => {
    const ws = new WebSocket(url); let id = 0; const wait = new Map(); const on = []
    ws.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id) { wait.get(d.id)?.(d.result ?? d.error); wait.delete(d.id) } else on.forEach((f) => f(d)) }
    ws.onerror = () => fail(new Error('ws ' + url))
    ws.onopen = () => ok({ on, ws, send: (method, params = {}) => new Promise((r) => { wait.set(++id, r); ws.send(JSON.stringify({ id, method, params })) }) })
  })
}

async function start(mode, extra) {
  const dir = mkdtempSync(join(tmpdir(), 'cereal-measure-')); const port = nextPort++
  const args = [...KDRIVER, `--user-data-dir=${dir}`, ...EXTRA[extra], ...(mode === 'headless' ? ['--headless=new'] : ['--window-position=5000,5000']), `--remote-debugging-port=${port}`]
  const t0 = performance.now()
  const proc = spawn(CHROME, args, { stdio: 'ignore' })
  const c = { dir, port, proc, pid: proc.pid, exited: new Promise((r) => proc.on('exit', r)) }
  open.add(c)
  for (;;) { // ready = DevTools answers and there is a page
    try { const t = (await (await fetch(`http://127.0.0.1:${port}/json/list`)).json()).find((x) => x.type === 'page'); if (t) { c.page = await cdp(t.webSocketDebuggerUrl); break } } catch {}
    if (performance.now() - t0 > 30000) throw new Error('no start'); await sleep(20)
  }
  c.startMs = Math.round(performance.now() - t0)
  await c.page.send('Page.enable')
  return c
}
async function go(c, page) {
  const t0 = performance.now()
  await c.page.send('Page.navigate', { url: PAGES[page] ?? page })
  // Not Page.loadEventFired: the start page's own load event can arrive late and count for the new page.
  const ready = async () => (await c.page.send('Runtime.evaluate', { expression: `document.readyState==='complete' && (location.href!=='about:blank' || ${(PAGES[page] ?? page) === 'about:blank'})` })).result?.value
  while (!(await ready()) && performance.now() - t0 < 20000) await sleep(50)
  c.loadMs = Math.round(performance.now() - t0)
}
/** The main process, its descendants, and anything else naming its profile directory. */
function pids(c) {
  const rows = sh('ps', ['-axww', '-o', 'pid=,ppid=,rss=,time=,command=']).trim().split('\n').map((l) => /^\s*(\d+)\s+(\d+)\s+(\d+)\s+(\S+)\s+(.*)$/.exec(l)).filter(Boolean)
  const set = new Set([c.pid]); let n
  do { n = set.size; for (const r of rows) if (set.has(+r[2]) || r[5].includes(`--user-data-dir=${c.dir}`)) set.add(+r[1]) } while (set.size > n)
  return rows.filter((r) => set.has(+r[1]))
}
const secs = (t) => t.split(':').reduce((a, b) => a * 60 + +b, 0)
const cpuSecs = (c) => +pids(c).reduce((a, r) => a + secs(r[4]), 0).toFixed(1)
const MB = { B: 1 / 1048576, KB: 1 / 1024, MB: 1, GB: 1024 }
function measure(c, tries = 3) {
  const rows = pids(c); const f = sh('footprint', rows.flatMap((r) => ['-p', r[1]]))
  // One "Footprint: N MB" per process, in the header line "name [pid]: 64-bit Footprint: 27 MB (...)".
  const each = [...f.matchAll(/\[(\d+)\].*?Footprint: ([\d.]+) (\w+)/g)].map((m) => [+m[1], m[2] * MB[m[3]]])
  if (each.length !== rows.length && tries > 1) return measure(c, tries - 1) // a process came or went in between
  // The summary counts memory shared inside the tree once; the per-process figures add up to about the same.
  const total = /Summary Footprint: ([\d.]+) (\w+)/.exec(f)
  const kind = (r) => /--type=([\w-]+)/.exec(r[5])?.[1] ?? 'browser'
  const by = {}; for (const r of rows) { const k = kind(r); by[k] = Math.round((by[k] ?? 0) + (each.find((e) => e[0] === +r[1])?.[1] ?? NaN)) }
  return { footprint: Math.round(total[1] * MB[total[2]]), missed: rows.filter((r) => !each.some((e) => e[0] === +r[1])).map((r) => r[5].slice(0, 60)).join() || undefined, rss: Math.round(rows.reduce((a, r) => a + +r[3], 0) / 1024), procs: rows.length, renderers: rows.filter((r) => kind(r) === 'renderer').length, cpuS: +rows.reduce((a, r) => a + secs(r[4]), 0).toFixed(1), peakSum: Math.round([...f.matchAll(/phys_footprint_peak: ([\d.]+) (\w+)/g)].reduce((x, m) => x + m[1] * MB[m[2]], 0)), by }
}
const title = async (c) => (await c.page.send('Runtime.evaluate', { expression: 'document.title+" | "+document.images.length+" imgs | "+document.body.innerText.length+" chars"' })).result?.value
async function stop(c) {
  const t0 = performance.now()
  const v = await (await fetch(`http://127.0.0.1:${c.port}/json/version`)).json()
  const b = await cdp(v.webSocketDebuggerUrl); b.send('Browser.close')
  await Promise.race([c.exited, sleep(10000).then(() => c.proc.kill('SIGKILL'))])
  c.stopMs = Math.round(performance.now() - t0); clean(c)
}
function clean(c) { // only processes naming our own profile directory
  for (const r of pids(c)) try { process.kill(+r[1], 'SIGKILL') } catch {}
  try { rmSync(c.dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }) } catch {}
  open.delete(c)
}
process.on('exit', () => open.forEach(clean)); process.on('SIGINT', () => process.exit(1)); process.on('SIGTERM', () => process.exit(1))
const out = (o) => console.log(JSON.stringify(o))

const [cmd, ...a] = process.argv.slice(2)
if (cmd === 'probe') { // probe <url>...
  for (const url of a) { const c = await start('headless', 'std'); await go(c, url); await sleep(4000); out({ url, load: c.loadMs, title: await title(c), ...measure(c) }); await stop(c) }
} else if (cmd === 'single') { // single <settle s> <mode:extra:page>... : started one after another, settle together, at most 4 open
  const settle = +a[0] * 1000
  for (let i = 1; i < a.length; i += 4) {
    const cs = []
    for (const spec of a.slice(i, i + 4)) { const [mode, extra, page] = spec.split(':'); const c = await start(mode, extra); c.spec = spec; await go(c, page); cs.push(c) }
    await sleep(settle)
    for (const c of cs) { const m = measure(c); const t = await title(c); await stop(c); out({ spec: c.spec, ...m, startMs: c.startMs, loadMs: c.loadMs, stopMs: c.stopMs, title: t }) }
  }
} else if (cmd === 'scale') { // scale <settle s> <mode:extra:page> <n>... : n at once
  const [mode, extra, page] = a[1].split(':')
  for (const n of a.slice(2).map(Number)) {
    if (n > 6 || freePct() < 30) { out({ n, skipped: true, free: freePct() }); continue }
    const free0 = freePct(); const t0 = performance.now()
    const cs = await Promise.all(Array.from({ length: n }, () => start(mode, extra))); const up = performance.now() - t0
    await Promise.all(cs.map((c) => go(c, page))); const loaded = performance.now() - t0
    const cpu = cs.map(cpuSecs)
    await sleep(+a[0] * 1000)
    const ms = cs.map((c) => measure(c)); const free1 = freePct(); const t1 = performance.now()
    await Promise.all(cs.map(stop))
    out({ spec: a[1], n, allUpMs: Math.round(up), allLoadedMs: Math.round(loaded), cpuAtLoad: +cpu.reduce((x, y) => x + y, 0).toFixed(1), total: ms.reduce((x, m) => x + m.footprint, 0), each: ms.map((m) => m.footprint), rssTotal: ms.reduce((x, m) => x + m.rss, 0), free0, free1, allStopMs: Math.round(performance.now() - t1) })
    await sleep(2000)
  }
} else if (cmd === 'grow') { // grow <wait s> <mode:extra> <page>... : one tab, page after page
  const [mode, extra] = a[1].split(':'); const c = await start(mode, extra)
  for (const page of a.slice(2)) { await go(c, page); await sleep(+a[0] * 1000); const m = measure(c); out({ spec: a[1], page, ...m }) }
  await stop(c)
}
process.exit(0)
```

</details>

[kdriver]: https://github.com/cdpdriver/kdriver/blob/0.7.2/core/src/commonMain/kotlin/dev/kdriver/core/browser/Config.kt
[calc]: https://chromium.googlesource.com/chromium/src/+/main/services/resource_coordinator/memory_instrumentation/queued_request_dispatcher.cc
[win]: https://chromium.googlesource.com/chromium/src/+/main/base/process/process_metrics_win.cc
[ms]: https://learn.microsoft.com/en-us/windows/win32/api/psapi/ns-psapi-process_memory_counters_ex
[concepts]: https://chromium.googlesource.com/chromium/src/+/main/docs/memory/key_concepts.md
[dev]: https://groups.google.com/a/chromium.org/g/chromium-dev/c/ELSYMXnvbBc
[gfx]: https://chromium.googlesource.com/chromium/src/+/main/docs/memory/graphics_metrics.md
[limit]: https://chromium.googlesource.com/chromium/src/+/main/content/browser/renderer_host/render_process_host_impl.cc
[bfcache]: https://web.dev/articles/bfcache
[linux]: https://computingforgeeks.com/install-lightpanda-headless-browser-linux/
[nbc]: https://www.notebookcheck.net/Checking-how-much-RAM-popular-Web-browsers-use.975889.0.html
