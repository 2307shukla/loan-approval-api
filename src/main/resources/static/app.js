'use strict';

// The token lives only in this tab and is gone when it closes.
let token = sessionStorage.getItem('token');
let selected = null;

const $ = id => document.getElementById(id);
const money = value => Number(value).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

// Server text is only ever set through textContent, never parsed as HTML.
function el(tag, text, className) {
  const node = document.createElement(tag);
  node.textContent = text;
  if (className) node.className = className;
  return node;
}

function say(text, bad) {
  const box = $('message');
  box.textContent = text;
  box.className = bad ? 'bad' : 'good';
  box.hidden = !text;
  if (text) box.scrollIntoView({ block: 'nearest' });
}

async function api(method, path, params, body) {
  const query = params ? '?' + new URLSearchParams(params) : '';
  const headers = {};
  if (token && !path.startsWith('/api/auth/')) headers.Authorization = 'Bearer ' + token;
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch(path + query, { method, headers, body: body && JSON.stringify(body) });
  const data = await response.json().catch(() => null);
  if (response.ok) return data;
  if (response.status === 401 && headers.Authorization) {
    signOut();
    throw new Error('Your sign-in has expired. Please sign in again.');
  }
  if (response.status === 429) throw new Error('Too many requests. Wait a minute and try again.');
  throw new Error((data && data.message) || 'Request failed (' + response.status + ')');
}

// Disables the form while it works and shows any error to the user.
function onSubmit(id, handler) {
  $(id).addEventListener('submit', async event => {
    event.preventDefault();
    const form = event.target;
    const values = Object.fromEntries(new FormData(form));
    const buttons = form.querySelectorAll('button');
    buttons.forEach(b => { b.disabled = true; });
    say('');
    try {
      await handler(values, event.submitter, form);
    } catch (error) {
      say(error.message, true);
    } finally {
      buttons.forEach(b => { b.disabled = false; });
    }
  });
}

function show(username) {
  $('signin').hidden = Boolean(token);
  $('app').hidden = !token;
  $('signout').hidden = !token;
  $('who').textContent = token ? username || sessionStorage.getItem('user') || '' : '';
}

function signOut() {
  token = null;
  selected = null;
  sessionStorage.clear();
  document.querySelectorAll('form').forEach(form => form.reset());
  ['loans', 'history', 'schedule', 'detail-title', 'detail-reason', 'balance'].forEach(id => $(id).replaceChildren());
  $('loan-form').elements.customerId.replaceChildren();
  $('no-loans').hidden = false;
  $('detail').hidden = true;
  show();
}

async function loadCustomers() {
  const customers = await api('GET', '/api/customer/all');
  const select = $('loan-form').elements.customerId;
  const options = customers.map(c => {
    const option = el('option', c.customerId + ' (' + c.name + ')');
    option.value = c.customerId;
    return option;
  });
  if (!options.length) {
    const hint = el('option', 'Add a customer first (step 1)');
    hint.value = '';
    options.push(hint);
  }
  select.replaceChildren(...options);
  $('loan-form').querySelector('button').disabled = !customers.length;
}

async function loadLoans() {
  const loans = await api('GET', '/api/loan/all');
  $('no-loans').hidden = loans.length > 0;
  $('loans').replaceChildren(...loans.reverse().map(loan => {
    const button = el('button', '', 'loan');
    button.type = 'button';
    button.append(
      el('span', '#' + loan.id + ' ' + loan.customerId + ', ' + money(loan.loanAmount)),
      el('span', loan.decision, 'badge ' + loan.decision.toLowerCase()));
    button.addEventListener('click', () => openLoan(loan.id).catch(e => say(e.message, true)));
    const item = el('li', '');
    item.append(button);
    return item;
  }));
}

async function openLoan(id) {
  const [loan, history] = await Promise.all([
    api('GET', '/api/loan/' + id), api('GET', '/api/loan/' + id + '/history')]);
  selected = loan;
  const approved = loan.decision === 'APPROVED' && loan.interestRate !== null;
  $('detail').hidden = false;
  $('detail-title').textContent = 'Loan #' + loan.id + ': ' + loan.decision;
  $('detail-reason').textContent = loan.reason + '. Credit score ' + loan.creditScore
    + (approved ? ', ' + loan.interestRate + '% a year, ' + money(loan.monthlyInstallment) + ' a month.' : '.');
  const officer = sessionStorage.getItem('role') === 'ADMIN';
  $('review').hidden = !(officer && loan.decision === 'PENDING');
  $('repayment').hidden = !approved;
  $('history').replaceChildren(...history.map(h =>
    el('li', h.decision + ' by ' + h.actor + ' on ' + new Date(h.createdAt).toLocaleString() + ': ' + h.note)));
  if (!approved) return;

  const [balance, rows] = await Promise.all([
    api('GET', '/api/loan/' + id + '/balance'), api('GET', '/api/loan/' + id + '/schedule')]);
  $('balance').textContent = 'Paid ' + money(balance.paid) + ' of ' + money(balance.totalPayable)
    + '. Outstanding ' + money(balance.outstanding) + ' (' + balance.status + ').';
  $('pay-form').hidden = balance.status === 'CLOSED';
  $('pay-form').elements.amount.value = Math.min(loan.monthlyInstallment, balance.outstanding).toFixed(2);
  $('schedule').replaceChildren(...rows.map(row => {
    const line = el('tr', '');
    line.append(el('td', row.month), ...[row.payment, row.principal, row.interest, row.balance]
      .map(v => el('td', money(v))));
    return line;
  }));
}

onSubmit('auth-form', async (values, button, form) => {
  const credentials = { username: values.username, password: values.password };
  if (button && button.value === 'register') await api('POST', '/api/auth/register', null, credentials);
  const session = await api('POST', '/api/auth/login', null, credentials);
  token = session.token;
  sessionStorage.setItem('token', token);
  sessionStorage.setItem('role', session.role);
  sessionStorage.setItem('user', values.username);
  form.reset();
  show(values.username);
  await Promise.all([loadCustomers(), loadLoans()]);
});

onSubmit('customer-form', async (values, button, form) => {
  await api('POST', '/api/customer/create', values);
  await loadCustomers();
  $('loan-form').elements.customerId.value = values.customerId;
  form.reset();
  say('Customer ' + values.customerId + ' added.');
});

onSubmit('loan-form', async values => {
  if (!values.monthlyIncome) delete values.monthlyIncome;
  const loan = await api('POST', '/api/loan/apply', values);
  await loadLoans();
  await openLoan(loan.id);
  say('Loan #' + loan.id + ': ' + loan.decision + '. ' + loan.reason + '.', loan.decision === 'REJECTED');
});

onSubmit('pay-form', async values => {
  await api('POST', '/api/payment/make', {
    customerId: selected.customerId, amount: values.amount, paymentType: 'UPI', loanId: selected.id });
  await openLoan(selected.id);
  say('Payment of ' + money(values.amount) + ' recorded.');
});

document.querySelectorAll('[data-decision]').forEach(button => button.addEventListener('click', async () => {
  try {
    await api('PUT', '/api/loan/' + selected.id + '/review', { decision: button.dataset.decision });
    await loadLoans();
    await openLoan(selected.id);
    say('Decision recorded.');
  } catch (error) {
    say(error.message, true);
  }
}));

$('signout').addEventListener('click', () => { say(''); signOut(); });

show();
if (token) Promise.all([loadCustomers(), loadLoans()]).catch(e => say(e.message, true));
