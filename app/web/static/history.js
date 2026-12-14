import { html, api, AuthError, plural, dayLabel, toast, confirmModal } from './lib.js';
import { tr, LOC } from './i18n.js';
import { $, state, MONTHS, W0, WD, ymd, dropHeatCache, ic, empty, runs, histRow, refreshRun, bindRuns, popIsOpen, popShut, popOpen, menuAbort, reveal, riseIn, goneRow } from './ui.js';

const step = (day, n) => ymd(new Date(new Date(day + 'T12:00:00').getTime() + n * 864e5));
const dayText = (day) => new Date(day + 'T12:00:00').toLocaleDateString(LOC, { weekday: 'short', day: 'numeric', month: 'long' });
const jumpBar = (day) => html`<div class="inline jump" style="margin:14px 0 6px">
  ${day ? html`<a class="btn ghost sq" href="/history/${step(day, -1)}" aria-label="${tr('Previous day')}">${ic('back')}</a>` : ''}
  <div class="menu" id="calmenu"><button class="btn ghost" id="calbtn" type="button" aria-haspopup="dialog" aria-expanded="false"><span>${day ? dayText(day) : tr('Go to a day')}</span>${ic('down')}</button>
    <div class="pop cal" role="dialog" aria-label="${tr('Choose a day')}" hidden></div></div>
  ${day && day < ymd(new Date()) ? html`<a class="btn ghost sq" href="/history/${step(day, 1)}" aria-label="${tr('Next day')}">${ic('next')}</a>` : ''}
  ${day ? html`<a class="btn ghost" href="/history">${tr('All')}</a>` : ''}</div>`;

/** Calendar in the menu: month back and forward, the future is disabled. */
function calHook(day, navigate) {
  const menu = $('#calmenu'), pop = menu.querySelector('.pop'), btn = $('#calbtn');
  const today = ymd(new Date());
  let [y, m] = (day || today).split('-').map(Number); m -= 1;
  let pick = false; // true: choosing a month or year instead of a day
  const hd = (label, nextOff) => `<div class="calh"><button type="button" data-m="-1" aria-label="${tr('Previous')}">${ic('back').__raw}</button><button type="button" class="calt cap" data-pick>${label}</button><button type="button" data-m="1" aria-label="${tr('Next')}"${nextOff ? ' disabled' : ''}>${ic('next').__raw}</button></div>`;
  const draw = () => {
    if (pick) {
      const now = new Date(), cur = ymd(now).slice(0, 7);
      const months = MONTHS.map((n, i) => { const k = `${y}-${String(i + 1).padStart(2, '0')}`; return `<button type="button" data-mo="${i}"${k > cur ? ' disabled' : ''}${k === (day || '').slice(0, 7) ? ' class="sel"' : k === cur ? ' class="td"' : ''}>${n}</button>`; }).join('');
      pop.innerHTML = `<div class="calh"><button type="button" data-y="-1" aria-label="${tr('Previous year')}">${ic('back').__raw}</button><b>${y}</b><button type="button" data-y="1" aria-label="${tr('Next year')}"${y >= now.getFullYear() ? ' disabled' : ''}>${ic('next').__raw}</button></div><div class="calm">${months}</div>`;
      return;
    }
    const first = new Date(y, m, 1), lead = (first.getDay() + W0) % 7, n = new Date(y, m + 1, 0).getDate();
    const title = first.toLocaleDateString(LOC, { month: 'long', year: 'numeric' });
    const cells = Array.from({ length: lead }, () => '<i></i>').concat(Array.from({ length: n }, (_, i) => {
      const d = ymd(new Date(y, m, i + 1));
      return `<button type="button" data-d="${d}"${d > today ? ' disabled' : ''}${d === day ? ' class="sel"' : d === today ? ' class="td"' : ''}>${i + 1}</button>`;
    }));
    pop.innerHTML = hd(title, ymd(new Date(y, m + 1, 1)) > today) + `<div class="calg">${WD.map((x) => `<span>${x}</span>`).join('')}${cells.join('')}</div>`;
  };
  const shut = () => { const inside = pop.contains(document.activeElement); popShut(pop); btn.setAttribute('aria-expanded', 'false'); if (inside) btn.focus({ preventScroll: true }); };
  btn.addEventListener('click', (e) => { e.stopPropagation(); if (popIsOpen(pop)) { shut(); return; } pick = false; draw(); popOpen(pop); btn.setAttribute('aria-expanded', 'true'); (pop.querySelector('.sel,.td') || pop.querySelector('button:not(:disabled)'))?.focus({ preventScroll: true }); }); // focus goes into the calendar
  document.addEventListener('click', (e) => { if (!pop.contains(e.target)) shut(); }, { signal: menuAbort() });
  pop.addEventListener('click', (e) => {
    e.stopPropagation();
    const mv = e.target.closest('[data-m]'), d = e.target.closest('[data-d]'), yr = e.target.closest('[data-y]'), mo = e.target.closest('[data-mo]');
    if (e.target.closest('[data-pick]')) { pick = true; draw(); return; }
    if (yr && !yr.disabled) { y += Number(yr.dataset.y); draw(); return; }
    if (mo && !mo.disabled) { m = Number(mo.dataset.mo); pick = false; draw(); return; }
    if (mv && !mv.disabled) { const t = new Date(y, m + Number(mv.dataset.m), 1); y = t.getFullYear(); m = t.getMonth(); draw(); }
    if (d && !d.disabled) { shut(); navigate('/history/' + d.dataset.d); }
  });
}

export function bindDelete(box, onGone) {
  if (!state.me?.authed) return;
  box.addEventListener('click', async (e) => {
    const b = e.target.closest('[data-del]'); if (!b || b.disabled) return;
    e.preventDefault(); e.stopPropagation();
    const row = b.closest('.row'), run = row.closest('.run');
    if (!(await confirmModal(tr('Remove "{title}" at {time} from your history? This can\'t be undone.', { title: (run || row).querySelector('.t').textContent, time: row.querySelector('.time').textContent }), { okLabel: tr('Delete'), danger: true }))) return;
    b.disabled = true; // two quick clicks must not delete twice
    try { await api('listens/' + b.dataset.del, { method: 'DELETE' }); dropHeatCache(); goneRow(run && run.querySelectorAll('.sub:not(.leaving)').length === 1 ? run : row, () => { if (run?.isConnected) refreshRun(run); onGone(); }); }
    catch (err) { b.disabled = false; if (!(err instanceof AuthError)) toast(err.message); } // an expired login already opened the login screen
  });
}

async function historyDay(day, navigate) {
  const [y, m, d] = day.split('-').map(Number);
  const start = new Date(y, m - 1, d).getTime() / 1000, end = new Date(y, m - 1, d + 1).getTime() / 1000;
  const items = []; let ts = end, track = 0;
  for (let i = 0; i < 10; i++) { // a day rarely has more than a few hundred listens
    const r = await api(`history?limit=200&ts=${ts}&track=${track}`);
    const part = r.items.filter((p) => p.ts >= start); items.push(...part);
    if (part.length < r.items.length || r.items.length < 200) break;
    ({ ts, trackId: track } = r.items[r.items.length - 1]);
  }
  const label = new Date(y, m - 1, d).toLocaleDateString(LOC, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
  return { title: label, back: ['/history', tr('History')], body: html`<h1 class="ttl cap">${label}</h1>
    <p class="muted" id="cnt" style="margin:6px 0 0">${items.length ? plural(items.length, 'listen', 'listens') : tr('Nothing played')}</p>${jumpBar(day)}
    <div id="hist" class="${items.length ? 'st' : ''}">${items.length ? html`<div class="list card">${runs(items).map(histRow)}</div>` : empty('clock', 'Nothing played on this day', 'Choose another day.')}</div>`,
  after() {
    calHook(day, navigate); reveal($('#hist')); bindRuns($('#hist'));
    bindDelete($('#hist'), () => { // the counter follows, and the last line leaves the empty-day message, not an empty card
      const left = $('#hist').querySelectorAll('[data-del]').length;
      $('#cnt').textContent = left ? plural(left, 'listen', 'listens') : tr('Nothing played');
      if (!left) $('#hist').innerHTML = empty('clock', 'Nothing played on this day', 'Choose another day.').__raw;
    });
  } };
}

export async function historyPage(day, navigate) {
  if (day) return historyDay(day, navigate);
  const first = await api('history?limit=60');
  const items = [...first.items], want = state.kept['/history'] || 60; // back from an album or artist: as far as you had loaded
  let full = items.length === 60;
  while (full && items.length < want) {
    const { ts, trackId } = items[items.length - 1], limit = Math.min(200, want - items.length);
    const part = (await api(`history?limit=${limit}&ts=${ts}&track=${trackId}`)).items;
    items.push(...part); full = part.length === limit;
  }
  return { title: tr('History'), body: html`<h1 class="ttl">${tr('History')}</h1><p class="muted" id="cnt" style="margin:6px 0 0">${plural(first.total, 'listen', 'listens')}</p>${jumpBar('')}<div id="hist" class="${first.items.length ? 'st' : ''}">${first.items.length ? '' : empty('clock', 'Nothing played yet', 'Your listens show up here as soon as they come in.')}</div>
    ${full ? html`<button class="btn ghost more" type="button" id="more">${tr('Load more')}</button>` : ''}`,
  after() {
    calHook('', navigate);
    const box = $('#hist'); let last = '', cursor = null, list = null;
    let tail = null; // last group on screen: a repeat can run over the page edge
    const add = (items) => {
      for (let g of runs(items)) {
        const d = dayLabel(g[0].ts);
        if (d !== last) {
          last = d; tail = null;
          const sec = document.createElement('section'); sec.className = 'dayg';
          sec.innerHTML = html`<a class="dayh" href="/history/${ymd(new Date(g[0].ts * 1000))}"><b>${d}</b>${ic('next')}</a><div class="list card"></div>`.__raw;
          box.append(sec); list = sec.querySelector('.card');
        }
        if (tail && tail.g[0].trackId === g[0].trackId && tail.el.isConnected) {
          // lines deleted meanwhile must not come back when the group is rebuilt
          const kept = state.me?.authed ? tail.g.filter((p) => tail.el.querySelector(`[data-del="${p.trackId}/${p.ts}"]:not(.leaving *)`)) : tail.g;
          g = [...kept, ...g]; tail.el.remove();
        }
        list.insertAdjacentHTML('beforeend', histRow(g).__raw);
        tail = { g, el: list.lastElementChild };
      }
      if (items.length) cursor = items[items.length - 1];
      reveal(box);
    };
    add(items);
    riseIn(box.querySelectorAll('.dayh, .list > *'), 80);
    let total = first.total, loading = false;
    bindRuns(box);
    bindDelete(box, () => {
      $('#cnt').textContent = plural(--total, 'listen', 'listens');
      if (!box.querySelector('.row') && $('#more')?.hidden !== false) box.innerHTML = empty('clock', 'Nothing played yet', 'Your listens show up here as soon as they come in.').__raw;
    });
    const more = $('#more');
    more?.addEventListener('click', async () => {
      if (loading) return; // a double click would fetch the same page twice
      loading = true; more.disabled = true;
      try {
        const d = await api(`history?limit=60&ts=${cursor.ts}&track=${cursor.trackId}`);
        add(d.items); state.kept['/history'] = (state.kept['/history'] || 60) + d.items.length; if (d.items.length < 60) more.hidden = true;
      } catch { /* the button stays; try again */ } finally { loading = false; more.disabled = false; }
    });
  } };
}
