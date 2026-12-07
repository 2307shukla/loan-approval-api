'use strict';

const token = sessionStorage.getItem('token');
const $ = id => document.getElementById(id);
const money = v => Number(v || 0).toLocaleString('en-IN', { maximumFractionDigits: 0 });

// Server text only ever goes through textContent.
function el(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined && text !== null) node.textContent = text;
  if (className) node.className = className;
  return node;
}

function say(text, bad) {
  const box = $('message');
  box.textContent = text;
  box.className = bad ? 'bad' : 'good';
  box.hidden = !text;
}

async function api(method, path, params) {
  const query = params ? '?' + new URLSearchParams(params) : '';
  const response = await fetch(path + query, { method, headers: { Authorization: 'Bearer ' + token } });
  if (response.status === 401 || response.status === 403) {
    $('dash').hidden = true;
    $('signin').hidden = false;
    throw new Error('Officer sign-in required');
  }
  if (!response.ok) {
    const data = await response.json().catch(() => null);
    throw new Error((data && data.message) || 'Request failed (' + response.status + ')');
  }
  return response;
}

function bars(target, entries, className) {
  const box = $(target);
  box.replaceChildren();
  const max = Math.max(1, ...entries.map(e => e[1]));
  for (const [label, value] of entries) {
    const row = el('div', null, 'bar-row');
    row.append(el('span', label, 'bar-label'));
    const track = el('span', null, 'bar-track');
    const fill = el('span', null, 'bar-fill ' + (className ? className(label) : ''));
    fill.style.width = (100 * value / max) + '%';
    track.append(fill);
    row.append(track, el('span', String(value), 'bar-value'));
    box.append(row);
  }
}

function card(label, value) {
  const c = el('div', null, 'card');
  c.append(el('div', value, 'card-value'), el('div', label, 'card-label'));
  return c;
}

async function load() {
  if (!token) {
    $('signin').hidden = false;
    return;
  }
  say('');
  const a = await (await api('GET', '/api/admin/analytics')).json();
  $('dash').hidden = false;
  $('cards').replaceChildren(
    card('Applications', a.totalApplications),
    card('Approval rate', a.approvalRatePercent + '%'),
    card('Approved amount', money(a.approvedAmount)),
    card('Outstanding', money(a.outstandingAmount)),
    card('Avg credit score', a.averageCreditScore),
    card('Fraud-flagged', a.fraudFlagged),
    card('Docs to review', a.documentsAwaitingReview),
    card('Payments', a.paymentsCount));
  bars('decisions', Object.entries(a.byDecision), l => l.toLowerCase());
  bars('risk', Object.entries(a.byRiskGrade), l => ({ LOW: 'approved', MEDIUM: 'pending', HIGH: 'rejected' })[l]);
  bars('months', Object.entries(a.applicationsByMonth));

  const docs = await (await api('GET', '/api/admin/documents/pending')).json();
  const body = $('docs');
  body.replaceChildren();
  if (!docs.length) body.append(rowOf(['No documents waiting', '', '', '', '', '', '']));
  for (const d of docs) {
    const tr = rowOf([d.id, d.customerId, d.docType, d.filename, d.status, d.note || '']);
    const td = el('td');
    for (const status of ['VERIFIED', 'REJECTED']) {
      const b = el('button', status === 'VERIFIED' ? 'Verify' : 'Reject', status === 'REJECTED' ? 'secondary' : '');
      b.addEventListener('click', () => act(() => api('PUT', '/api/documents/' + d.id + '/verify', { status })));
      td.append(b);
    }
    tr.append(td);
    body.append(tr);
  }

  const audit = await (await api('GET', '/api/admin/audit', { limit: 50 })).json();
  $('audit').replaceChildren(...audit.map(e =>
    rowOf([(e.createdAt || '').replace('T', ' ').slice(0, 19), e.actor, e.method + ' ' + e.path, e.status])));
}

function rowOf(cells) {
  const tr = el('tr');
  for (const c of cells) tr.append(el('td', c));
  return tr;
}

async function act(fn) {
  try {
    await fn();
    say('Saved');
    await load();
  } catch (e) {
    say(e.message, true);
  }
}

$('refresh').addEventListener('click', () => act(async () => {}));
$('csv').addEventListener('click', async () => {
  try {
    const blob = await (await api('GET', '/api/admin/reports/loans.csv')).blob();
    const link = el('a');
    link.href = URL.createObjectURL(blob);
    link.download = 'loan-report.csv';
    link.click();
    URL.revokeObjectURL(link.href);
  } catch (e) {
    say(e.message, true);
  }
});

load().catch(e => say(e.message, true));
