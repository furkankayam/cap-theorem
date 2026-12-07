// Ekranların ortak yardımcıları
const NODE_COLORS = { main: '#8b5cf6', dealer1: '#3b82f6', dealer2: '#10b981', dealer3: '#f59e0b', dealer4: '#ec4899' };
const colorOf = id => NODE_COLORS[id] || '#64748b';

const STATUS_TR = {
  OK: 'Kesinleşti',
  ACCEPTED_OFFLINE: 'Offline kabul edildi',
  TAKEN: 'Dolu',
  UNAVAILABLE: 'Reddedildi (CP)',
  CONFLICT: 'Çakışma',
};
const METRIC_TR = { OK: 'Kesin satış', ACCEPTED_OFFLINE: 'Offline satış', TAKEN: 'Dolu', UNAVAILABLE: 'CP red', CONFLICT: 'Çakışma' };

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

async function api(base, path, opts = {}) {
  const res = await fetch(base + path, {
    headers: { 'Content-Type': 'application/json' },
    signal: AbortSignal.timeout(2500),
    ...opts,
  });
  if (!res.ok) throw new Error(res.status + ' ' + res.statusText);
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}
const post = (base, path, body) => api(base, path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) });
const del = (base, path) => api(base, path, { method: 'DELETE' });

function fmtAgo(ms) {
  if (ms === null || ms === undefined) return '—';
  if (ms < 1500) return 'şimdi';
  return Math.round(ms / 1000) + ' sn önce';
}
const fmtTime = t => new Date(t).toLocaleTimeString('tr-TR');

/**
 * seats: [{id,status,buyer,soldBy,saleId}], cols: sütun sayısı
 * opts.onClick(seat): boş koltuğa tıklama; opts.marks: {seatId: 'diverged'|'double'}
 */
function renderSeats(el, seats, cols, opts = {}) {
  el.style.gridTemplateColumns = `repeat(${cols}, 1fr)`;
  el.classList.toggle('compact', !!opts.compact);
  el.innerHTML = '';
  for (const s of seats) {
    const d = document.createElement('div');
    d.className = `seat ${s.status}`;
    d.textContent = s.id;
    if (s.status !== 'FREE') {
      d.style.background = colorOf(s.soldBy);
      d.title = `${s.id} · ${s.status} · ${s.buyer} (${s.soldBy})`;
    } else {
      d.title = `${s.id} · boş`;
    }
    const mark = opts.marks && opts.marks[s.id];
    if (mark) d.classList.add(mark);
    if (opts.onClick && s.status === 'FREE') {
      d.classList.add('clickable');
      d.onclick = () => opts.onClick(s);
    }
    el.appendChild(d);
  }
}

function renderLegend(el, nodeIds) {
  el.innerHTML = nodeIds.map(id => `<span><i class="dot" style="background:${colorOf(id)}"></i>${esc(id)}</span>`).join('')
    + '<span><i class="dot" style="background:#1a2030;border:1px solid #2a3142"></i>boş</span>'
    + '<span>kesikli çerçeve = senkron bekliyor (PENDING)</span>';
}

function renderMetrics(el, m) {
  el.innerHTML = Object.keys(METRIC_TR).map(k =>
    `<div class="metric"><b>${m?.[k] ?? 0}</b><small>${METRIC_TR[k]}</small></div>`).join('');
}

function renderLog(el, log) {
  el.innerHTML = (log || []).map(e =>
    `<div class="${esc(e.level)}"><span class="t">${fmtTime(e.at)}</span>${esc(e.text)}</div>`).join('')
    || '<span class="muted">Henüz olay yok</span>';
}

function renderConflicts(el, conflicts) {
  if (!conflicts || conflicts.length === 0) {
    el.innerHTML = '<span class="muted">Çakışma yok</span>';
    return;
  }
  el.innerHTML = `<table><tr><th>Koltuk</th><th>Kazanan</th><th>Kaybeden (iade)</th><th>Zaman</th></tr>${
    conflicts.map(c => `<tr><td><b>${esc(c.seatId)}</b></td>
      <td><i class="dot" style="background:${colorOf(c.winnerDealer)}"></i> ${esc(c.winnerDealer)} · ${esc(c.winnerBuyer)}</td>
      <td><i class="dot" style="background:${colorOf(c.loserDealer)}"></i> ${esc(c.loserDealer)} · ${esc(c.loserBuyer)}</td>
      <td class="muted">${fmtTime(c.detectedAt)}</td></tr>`).join('')}</table>`;
}

function poll(fn, ms = 1000) {
  let running = false;
  const tick = async () => {
    if (running) return;
    running = true;
    try { await fn(); } finally { running = false; }
  };
  tick();
  return setInterval(tick, ms);
}
