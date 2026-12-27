// HelpDesk Pro frontend: plain JavaScript, no build step.
// A tiny hash router (#/tickets, #/tickets/12, ...) renders views into <main id="app">.

const app = document.getElementById('app');
const SESSION_KEY = 'helpdesk.session';

// ---------------------------------------------------------------------------
// Session (JWT + user) kept in localStorage
// ---------------------------------------------------------------------------
let session = loadSession();

function loadSession() {
  try { return JSON.parse(localStorage.getItem(SESSION_KEY)) || null; } catch { return null; }
}
function saveSession(s) {
  session = s;
  try { s ? localStorage.setItem(SESSION_KEY, JSON.stringify(s)) : localStorage.removeItem(SESSION_KEY); } catch { /* private mode */ }
}
const me = () => session?.user;
const isStaff = () => ['AGENT', 'ADMIN'].includes(me()?.role);
const isAdmin = () => me()?.role === 'ADMIN';

// ---------------------------------------------------------------------------
// API helper: adds the token, turns problem+json errors into exceptions
// ---------------------------------------------------------------------------
class ApiError extends Error {
  constructor(status, problem) {
    super(problem?.detail || `Request failed (${status})`);
    this.status = status;
    this.errors = problem?.errors || {};
  }
}

async function api(path, { method = 'GET', body } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (session?.token) headers.Authorization = `Bearer ${session.token}`;

  const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;

  if (res.status === 401 && session && !path.startsWith('/api/auth/')) {
    saveSession(null);
    toast('Your session expired. Please log in again.', true);
    go('#/login');
    throw new ApiError(401, data);
  }
  if (!res.ok) throw new ApiError(res.status, data);
  return data;
}

// ---------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------
const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) =>
  ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

const pretty = (e) => e ? e.charAt(0) + e.slice(1).toLowerCase().replace('_', ' ') : '';
const statusBadge = (s) => `<span class="badge s-${s}">${pretty(s)}</span>`;
const priorityBadge = (p) => `<span class="badge p-${p}">${pretty(p)}</span>`;

function ago(iso) {
  if (!iso) return '';
  const secs = Math.round((Date.now() - new Date(iso).getTime()) / 1000);
  if (secs < 60) return 'just now';
  const mins = Math.round(secs / 60);
  if (mins < 60) return `${mins} min ago`;
  const hrs = Math.round(mins / 60);
  if (hrs < 24) return `${hrs} h ago`;
  const days = Math.round(hrs / 24);
  if (days < 30) return `${days} d ago`;
  return new Date(iso).toLocaleDateString();
}
const fullDate = (iso) => iso ? new Date(iso).toLocaleString() : '—';

function toast(message, isError = false) {
  const el = document.createElement('div');
  el.className = 'toast' + (isError ? ' error' : '');
  el.textContent = message;
  document.getElementById('toasts').appendChild(el);
  setTimeout(() => el.remove(), 4000);
}

const go = (hash) => { if (location.hash === hash) render(); else location.hash = hash; };

function showFieldErrors(form, errors) {
  form.querySelectorAll('.error').forEach((e) => e.remove());
  for (const [field, msg] of Object.entries(errors || {})) {
    const input = form.querySelector(`[name="${field}"]`);
    if (input) input.insertAdjacentHTML('afterend', `<div class="error">${esc(field)} ${esc(msg)}</div>`);
  }
}

// ---------------------------------------------------------------------------
// Router
// ---------------------------------------------------------------------------
const routes = [
  { pattern: /^#\/login$/, view: loginView, public: true },
  { pattern: /^#\/register$/, view: registerView, public: true },
  { pattern: /^#\/tickets$/, view: ticketsView },
  { pattern: /^#\/tickets\/new$/, view: newTicketView },
  { pattern: /^#\/tickets\/(\d+)$/, view: ticketView },
  { pattern: /^#\/users$/, view: usersView, admin: true },
];

async function render() {
  const hash = location.hash || '#/tickets';
  const route = routes.find((r) => r.pattern.test(hash));
  if (!route) return go('#/tickets');
  if (!route.public && !session) return go('#/login');
  if (route.public && session) return go('#/tickets');
  if (route.admin && !isAdmin()) return go('#/tickets');

  renderChrome(hash);
  app.innerHTML = '<div class="spinner">Loading…</div>';
  try {
    await route.view(...hash.match(route.pattern).slice(1));
  } catch (e) {
    if (e.status === 401) return;
    app.innerHTML = `<div class="card card-body empty">${esc(e.message)}<br><br><a href="#/tickets">Back to tickets</a></div>`;
  }
  window.scrollTo(0, 0);
}

function renderChrome(hash) {
  const bar = document.getElementById('topbar');
  bar.hidden = !session;
  if (!session) return;
  const link = (href, label, match) =>
    `<a href="${href}" class="${match.test(hash) ? 'active' : ''}">${label}</a>`;
  document.getElementById('nav').innerHTML =
    link('#/tickets', isStaff() ? 'Queue' : 'My tickets', /^#\/tickets(\/\d+)?$/) +
    link('#/tickets/new', 'New ticket', /^#\/tickets\/new$/) +
    (isAdmin() ? link('#/users', 'Users', /^#\/users$/) : '') +
    (isStaff() ? '<a href="/swagger-ui.html" target="_blank" rel="noopener" class="hide-sm">API docs</a>' : '');
  document.getElementById('who').innerHTML = `
    <span class="name">${esc(me().fullName)}</span>
    <span class="role">${esc(me().role)}</span>
    <button class="btn" id="logout">Log out</button>`;
  document.getElementById('logout').onclick = () => { saveSession(null); toast('Logged out'); go('#/login'); };
}

window.addEventListener('hashchange', render);
render();

// ---------------------------------------------------------------------------
// Views: login & register
// ---------------------------------------------------------------------------
const DEMO = [
  ['admin@helpdesk.local', 'Admin', 'Alex Morgan'],
  ['priya@helpdesk.local', 'Agent', 'Priya Patel'],
  ['sam@example.com', 'User', 'Sam Lee'],
];

function authShell(inner) {
  return `
  <div class="card auth">
    <div class="auth-side">
      <h1>HelpDesk Pro</h1>
      <p>Raise a support ticket, follow every update, and get it resolved.</p>
      <ul>
        <li>Track tickets from open to closed</li>
        <li>Talk with support in one thread</li>
        <li>Agents triage, assign and prioritise</li>
        <li>Secured with JWT and role-based access</li>
      </ul>
    </div>
    <div class="auth-form">${inner}</div>
  </div>`;
}

async function loginView() {
  app.innerHTML = authShell(`
    <h2>Log in</h2>
    <p>Welcome back. Use your account or a demo login below.</p>
    <form id="login" novalidate>
      <div class="field"><label for="email">Email</label><input id="email" name="email" type="email" autocomplete="username" required></div>
      <div class="field"><label for="password">Password</label><input id="password" name="password" type="password" autocomplete="current-password" required></div>
      <div class="field"><button class="btn btn-primary btn-block" type="submit">Log in</button></div>
    </form>
    <p class="small muted" style="margin-top:16px">No account yet? <a href="#/register">Create one</a></p>
    <div class="demo">
      <h3>Demo accounts</h3>
      <p class="small muted" style="margin:4px 0 0">Password for all: <code>Password1!</code></p>
      <div class="demo-list">
        ${DEMO.map(([email, role, name]) => `
          <button type="button" class="btn demo-btn" data-email="${email}">
            <span>${name} <span class="muted small">${email}</span></span><span class="role">${role}</span>
          </button>`).join('')}
      </div>
    </div>`);

  const form = document.getElementById('login');
  const submit = async () => {
    const btn = form.querySelector('button[type=submit]');
    btn.disabled = true;
    try {
      const res = await api('/api/auth/login', { method: 'POST', body: { email: form.email.value, password: form.password.value } });
      saveSession({ token: res.token, user: res.user });
      toast(`Welcome, ${res.user.fullName}`);
      go('#/tickets');
    } catch (e) {
      toast(e.message, true);
      showFieldErrors(form, e.errors);
    } finally { btn.disabled = false; }
  };
  form.onsubmit = (e) => { e.preventDefault(); submit(); };
  app.querySelectorAll('.demo-btn').forEach((b) => b.onclick = () => {
    form.email.value = b.dataset.email;
    form.password.value = 'Password1!';
    submit();
  });
}

async function registerView() {
  app.innerHTML = authShell(`
    <h2>Create an account</h2>
    <p>You'll be able to raise and follow your own tickets.</p>
    <form id="register" novalidate>
      <div class="field"><label for="fullName">Full name</label><input id="fullName" name="fullName" autocomplete="name" required></div>
      <div class="field"><label for="email">Email</label><input id="email" name="email" type="email" autocomplete="email" required></div>
      <div class="field"><label for="password">Password</label><input id="password" name="password" type="password" autocomplete="new-password" minlength="8" required>
        <div class="small muted" style="margin-top:4px">At least 8 characters.</div></div>
      <div class="field"><button class="btn btn-primary btn-block" type="submit">Create account</button></div>
    </form>
    <p class="small muted" style="margin-top:16px">Already registered? <a href="#/login">Log in</a></p>`);

  const form = document.getElementById('register');
  form.onsubmit = async (e) => {
    e.preventDefault();
    const btn = form.querySelector('button[type=submit]');
    btn.disabled = true;
    try {
      const res = await api('/api/auth/register', { method: 'POST', body: {
        fullName: form.fullName.value, email: form.email.value, password: form.password.value } });
      saveSession({ token: res.token, user: res.user });
      toast('Account created');
      go('#/tickets');
    } catch (err) {
      toast(err.message, true);
      showFieldErrors(form, err.errors);
    } finally { btn.disabled = false; }
  };
}

// ---------------------------------------------------------------------------
// View: ticket list (queue for staff, "my tickets" for users)
// ---------------------------------------------------------------------------
const listState = { status: '', priority: '', q: '', assignedToMe: false, sort: 'updated', page: 0 };

async function ticketsView() {
  const staff = isStaff();
  app.innerHTML = `
    <div class="page-head">
      <div>
        <h1>${staff ? 'Ticket queue' : 'My tickets'}</h1>
        <p>${staff ? 'Every ticket from every customer.' : 'Everything you have asked support about.'}</p>
      </div>
      <a class="btn btn-primary" href="#/tickets/new">+ New ticket</a>
    </div>
    ${staff ? '<div class="stats" id="stats"></div>' : ''}
    <div class="card">
      <form class="filters" id="filters">
        <input type="search" name="q" placeholder="Search by title or #id" value="${esc(listState.q)}" aria-label="Search">
        <select name="status" aria-label="Status">
          <option value="">All statuses</option>
          ${['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'].map((s) => `<option value="${s}" ${listState.status === s ? 'selected' : ''}>${pretty(s)}</option>`).join('')}
        </select>
        <select name="priority" aria-label="Priority">
          <option value="">All priorities</option>
          ${['URGENT', 'HIGH', 'MEDIUM', 'LOW'].map((p) => `<option value="${p}" ${listState.priority === p ? 'selected' : ''}>${pretty(p)}</option>`).join('')}
        </select>
        <select name="sort" aria-label="Sort">
          <option value="updated" ${listState.sort === 'updated' ? 'selected' : ''}>Recently updated</option>
          <option value="newest" ${listState.sort === 'newest' ? 'selected' : ''}>Newest first</option>
          <option value="oldest" ${listState.sort === 'oldest' ? 'selected' : ''}>Oldest first</option>
        </select>
        ${staff ? `<label class="check"><input type="checkbox" name="assignedToMe" ${listState.assignedToMe ? 'checked' : ''}> Assigned to me</label>` : ''}
      </form>
      <div id="list"></div>
    </div>`;

  const form = document.getElementById('filters');
  let debounce;
  const update = () => {
    listState.q = form.q.value.trim();
    listState.status = form.status.value;
    listState.priority = form.priority.value;
    listState.sort = form.sort.value;
    listState.assignedToMe = !!form.assignedToMe?.checked;
    listState.page = 0;
    loadList();
  };
  form.onsubmit = (e) => { e.preventDefault(); update(); };
  form.onchange = update;
  form.q.oninput = () => { clearTimeout(debounce); debounce = setTimeout(update, 300); };

  if (staff) loadStats(form);
  await loadList();
}

async function loadStats(form) {
  const s = await api('/api/tickets/stats');
  const card = (num, label, filter, alert = false) => `
    <button class="card stat ${alert && num > 0 ? 'alert' : ''}" data-filter='${JSON.stringify(filter)}'>
      <span class="num">${num}</span><span class="lbl">${label}</span>
    </button>`;
  const el = document.getElementById('stats');
  if (!el) return;
  el.innerHTML =
    card(s.byStatus.OPEN, 'Open', { status: 'OPEN' }) +
    card(s.byStatus.IN_PROGRESS, 'In progress', { status: 'IN_PROGRESS' }) +
    card(s.byStatus.RESOLVED, 'Resolved', { status: 'RESOLVED' }) +
    card(s.unassignedOpen, 'Unassigned', { status: 'OPEN' }, true) +
    card(s.urgentActive, 'Urgent & active', { priority: 'URGENT' }, true) +
    card(s.assignedToMe, 'Mine, active', { assignedToMe: true });
  el.querySelectorAll('.stat').forEach((b) => b.onclick = () => {
    const f = JSON.parse(b.dataset.filter);
    form.status.value = f.status || '';
    form.priority.value = f.priority || '';
    if (form.assignedToMe) form.assignedToMe.checked = !!f.assignedToMe;
    form.onchange();
  });
}

async function loadList() {
  const list = document.getElementById('list');
  if (!list) return;
  const params = new URLSearchParams({ page: listState.page, size: 15, sort: listState.sort });
  if (listState.status) params.set('status', listState.status);
  if (listState.priority) params.set('priority', listState.priority);
  if (listState.q) params.set('q', listState.q);
  if (listState.assignedToMe) params.set('assignedToMe', 'true');

  const data = await api(`/api/tickets?${params}`);
  if (data.totalElements === 0) {
    const filtered = listState.status || listState.priority || listState.q || listState.assignedToMe;
    list.innerHTML = `<div class="empty">${filtered ? 'No tickets match these filters.' :
      'No tickets yet. <a href="#/tickets/new">Raise your first ticket</a>.'}</div>`;
    return;
  }
  const staff = isStaff();
  const from = data.page * data.size + 1;
  const to = from + data.content.length - 1;
  list.innerHTML = `
    <table>
      <thead><tr>
        <th>Ticket</th><th>Status</th><th>Priority</th>
        ${staff ? '<th class="hide-sm">Requester</th>' : ''}
        <th class="hide-sm">Assignee</th><th>Updated</th>
      </tr></thead>
      <tbody>
        ${data.content.map((t) => `
          <tr data-id="${t.id}">
            <td class="title"><span class="id">#${t.id}</span>${esc(t.title)}</td>
            <td>${statusBadge(t.status)}</td>
            <td>${priorityBadge(t.priority)}</td>
            ${staff ? `<td class="hide-sm">${esc(t.requesterName)}</td>` : ''}
            <td class="hide-sm">${t.assigneeName ? esc(t.assigneeName) : '<span class="muted">Unassigned</span>'}</td>
            <td class="muted" title="${fullDate(t.updatedAt)}">${ago(t.updatedAt)}</td>
          </tr>`).join('')}
      </tbody>
    </table>
    <div class="pager">
      <span>Showing ${from}–${to} of ${data.totalElements}</span>
      <span class="btns">
        <button class="btn" id="prev" ${data.page === 0 ? 'disabled' : ''}>← Previous</button>
        <button class="btn" id="next" ${data.page + 1 >= data.totalPages ? 'disabled' : ''}>Next →</button>
      </span>
    </div>`;
  list.querySelectorAll('tbody tr').forEach((tr) => tr.onclick = () => go(`#/tickets/${tr.dataset.id}`));
  document.getElementById('prev').onclick = () => { listState.page--; loadList(); };
  document.getElementById('next').onclick = () => { listState.page++; loadList(); };
}

// ---------------------------------------------------------------------------
// View: new ticket
// ---------------------------------------------------------------------------
async function newTicketView() {
  app.innerHTML = `
    <a class="back" href="#/tickets">← Back to tickets</a>
    <div class="page-head"><div><h1>New ticket</h1><p>Tell us what's wrong. The more detail, the faster we can help.</p></div></div>
    <div class="card card-body" style="max-width:720px">
      <form id="new" novalidate>
        <div class="field"><label for="title">Subject</label>
          <input id="title" name="title" maxlength="150" placeholder="e.g. Can't log in after password reset" required></div>
        <div class="row field">
          <div><label for="category">Category</label>
            <select id="category" name="category">
              <option value="TECHNICAL">Technical problem</option>
              <option value="ACCOUNT">Account & login</option>
              <option value="BILLING">Billing</option>
              <option value="GENERAL" selected>General question</option>
            </select></div>
          <div><label for="priority">Priority</label>
            <select id="priority" name="priority">
              <option value="LOW">Low: whenever you can</option>
              <option value="MEDIUM" selected>Medium: affects my work</option>
              <option value="HIGH">High: blocking me</option>
              <option value="URGENT">Urgent: business is down</option>
            </select></div>
        </div>
        <div class="field"><label for="description">Description</label>
          <textarea id="description" name="description" maxlength="5000" rows="7" placeholder="What happened? What did you expect? Steps to reproduce…" required></textarea></div>
        <div class="field" style="display:flex; gap:10px; justify-content:flex-end">
          <a class="btn" href="#/tickets">Cancel</a>
          <button class="btn btn-primary" type="submit">Submit ticket</button>
        </div>
      </form>
    </div>`;

  const form = document.getElementById('new');
  form.title.focus();
  form.onsubmit = async (e) => {
    e.preventDefault();
    const btn = form.querySelector('button[type=submit]');
    btn.disabled = true;
    try {
      const t = await api('/api/tickets', { method: 'POST', body: {
        title: form.title.value, description: form.description.value,
        priority: form.priority.value, category: form.category.value } });
      toast(`Ticket #${t.id} created`);
      go(`#/tickets/${t.id}`);
    } catch (err) {
      toast(err.message, true);
      showFieldErrors(form, err.errors);
    } finally { btn.disabled = false; }
  };
}

// ---------------------------------------------------------------------------
// View: ticket detail
// ---------------------------------------------------------------------------
function transitionLabel(from, to, staff) {
  if (to === 'IN_PROGRESS') return from === 'OPEN' ? 'Start work' : (staff ? 'Reopen' : 'Not fixed: reopen');
  if (to === 'RESOLVED') return 'Mark resolved';
  if (to === 'OPEN') return 'Send back to queue';
  if (to === 'CLOSED') {
    if (from === 'RESOLVED') return staff ? 'Close ticket' : 'Confirm fixed & close';
    return staff ? 'Close without fixing' : 'Cancel ticket';
  }
  return pretty(to);
}

async function ticketView(id) {
  const [t, comments, staffList] = await Promise.all([
    api(`/api/tickets/${id}`),
    api(`/api/tickets/${id}/comments`),
    isStaff() ? api('/api/users/staff') : Promise.resolve([]),
  ]);
  const staff = isStaff();

  app.innerHTML = `
    <a class="back" href="#/tickets">← Back to tickets</a>
    <div class="ticket-head">
      <h1><span class="id">#${t.id}</span> ${esc(t.title)}</h1>
      <div class="badges">${statusBadge(t.status)} ${priorityBadge(t.priority)}
        <span class="badge s-CLOSED">${pretty(t.category)}</span></div>
    </div>
    <div class="detail">
      <div class="stack">
        <div class="card card-body">
          <div class="small muted" style="margin-bottom:8px">${esc(t.requester.fullName)} opened this ${ago(t.createdAt)}</div>
          <p class="description">${esc(t.description)}</p>
        </div>
        <div class="card">
          <div class="card-body" style="padding-bottom:14px"><h2>Conversation</h2></div>
          <ul class="thread">
            ${comments.map((c) => c.systemGenerated ? `
              <li class="event">${esc(c.body)} · ${c.authorName === 'System' ? 'system' : esc(c.authorName)} · <span title="${fullDate(c.createdAt)}">${ago(c.createdAt)}</span></li>` : `
              <li>
                <div class="meta"><strong>${esc(c.authorName)}</strong>
                  ${c.authorRole && c.authorRole !== 'USER' ? '<span class="role">Support</span>' : ''}
                  <span title="${fullDate(c.createdAt)}">${ago(c.createdAt)}</span></div>
                <div class="body">${esc(c.body)}</div>
              </li>`).join('')}
          </ul>
          ${t.canComment ? `
            <form class="reply" id="reply">
              <label for="body" class="small">Add a reply</label>
              <textarea id="body" name="body" maxlength="4000" placeholder="${staff ? 'Reply to the customer…' : 'Add more detail or answer a question…'}" required></textarea>
              <div class="actions"><button class="btn btn-primary" type="submit">Send reply</button></div>
            </form>` : '<div class="reply"><div class="notice">This ticket is closed. Raise a new ticket if you still need help.</div></div>'}
        </div>
      </div>

      <aside class="card side">
        ${t.allowedTransitions.length ? `
          <div class="card-body">
            <h3>Actions</h3>
            <div class="actions-list">
              ${t.allowedTransitions.map((to) => `
                <button class="btn ${to === 'RESOLVED' || (to === 'CLOSED' && t.status === 'RESOLVED') || (to === 'IN_PROGRESS' && t.status === 'OPEN') ? 'btn-primary' : ''}"
                        data-to="${to}">${transitionLabel(t.status, to, staff)}</button>`).join('')}
            </div>
            ${staff ? '<input id="note" placeholder="Optional note for the history" style="margin-top:10px" maxlength="1000">' : ''}
          </div>` : ''}
        <div class="card-body">
          <h3>Details</h3>
          <dl class="kv">
            <dt>Requester</dt><dd>${esc(t.requester.fullName)}<div class="small muted">${esc(t.requester.email)}</div></dd>
            <dt>Assignee</dt><dd>${t.canManage ? `
              <select id="assignee" aria-label="Assignee">
                <option value="">Unassigned</option>
                ${staffList.map((u) => `<option value="${u.id}" ${t.assignee?.id === u.id ? 'selected' : ''}>${esc(u.fullName)}${u.id === me().id ? ' (me)' : ''}</option>`).join('')}
              </select>` : (t.assignee ? esc(t.assignee.fullName) : '<span class="muted">Not yet assigned</span>')}</dd>
            <dt>Priority</dt><dd>${t.canManage ? `
              <select id="priority" aria-label="Priority">
                ${['LOW', 'MEDIUM', 'HIGH', 'URGENT'].map((p) => `<option value="${p}" ${t.priority === p ? 'selected' : ''}>${pretty(p)}</option>`).join('')}
              </select>` : priorityBadge(t.priority)}</dd>
            <dt>Category</dt><dd>${pretty(t.category)}</dd>
            <dt>Created</dt><dd title="${fullDate(t.createdAt)}">${ago(t.createdAt)}</dd>
            <dt>Updated</dt><dd title="${fullDate(t.updatedAt)}">${ago(t.updatedAt)}</dd>
            ${t.resolvedAt ? `<dt>Resolved</dt><dd title="${fullDate(t.resolvedAt)}">${ago(t.resolvedAt)}</dd>` : ''}
            ${t.closedAt ? `<dt>Closed</dt><dd title="${fullDate(t.closedAt)}">${ago(t.closedAt)}</dd>` : ''}
          </dl>
        </div>
      </aside>
    </div>`;

  const act = async (fn, okMsg) => {
    try { await fn(); toast(okMsg); await ticketView(id); } catch (e) { toast(e.message, true); }
  };

  app.querySelectorAll('[data-to]').forEach((b) => b.onclick = () => {
    b.disabled = true;
    const note = document.getElementById('note')?.value || null;
    act(() => api(`/api/tickets/${id}/status`, { method: 'PATCH', body: { status: b.dataset.to, note } }),
      `Ticket is now ${pretty(b.dataset.to).toLowerCase()}`);
  });

  const assignee = document.getElementById('assignee');
  if (assignee) assignee.onchange = () => act(() => api(`/api/tickets/${id}/assignee`, {
    method: 'PATCH', body: { assigneeId: assignee.value ? Number(assignee.value) : null } }), 'Assignee updated');

  const priority = document.getElementById('priority');
  if (priority) priority.onchange = () => act(() => api(`/api/tickets/${id}/priority`, {
    method: 'PATCH', body: { priority: priority.value } }), 'Priority updated');

  const reply = document.getElementById('reply');
  if (reply) reply.onsubmit = (e) => {
    e.preventDefault();
    if (!reply.body.value.trim()) return toast('Write something first', true);
    reply.querySelector('button').disabled = true;
    act(() => api(`/api/tickets/${id}/comments`, { method: 'POST', body: { body: reply.body.value } }), 'Reply sent');
  };
}

// ---------------------------------------------------------------------------
// View: users (admin only)
// ---------------------------------------------------------------------------
async function usersView() {
  const users = await api('/api/users');
  app.innerHTML = `
    <div class="page-head"><div><h1>Users</h1>
      <p>Promote customers to agents or admins. New sign-ups always start as users.</p></div></div>
    <div class="card">
      <table>
        <thead><tr><th>Name</th><th>Email</th><th>Role</th><th class="hide-sm">Joined</th></tr></thead>
        <tbody>
          ${users.map((u) => `
            <tr style="cursor:default">
              <td class="title">${esc(u.fullName)}${u.id === me().id ? ' <span class="muted small">(you)</span>' : ''}</td>
              <td>${esc(u.email)}</td>
              <td><select data-user="${u.id}" ${u.id === me().id ? 'disabled title="You can\'t change your own role"' : ''} style="width:auto">
                ${['USER', 'AGENT', 'ADMIN'].map((r) => `<option value="${r}" ${u.role === r ? 'selected' : ''}>${pretty(r)}</option>`).join('')}
              </select></td>
              <td class="muted hide-sm">${new Date(u.createdAt).toLocaleDateString()}</td>
            </tr>`).join('')}
        </tbody>
      </table>
    </div>`;
  app.querySelectorAll('select[data-user]').forEach((s) => s.onchange = async () => {
    try {
      const u = await api(`/api/users/${s.dataset.user}/role`, { method: 'PATCH', body: { role: s.value } });
      toast(`${u.fullName} is now ${pretty(u.role).toLowerCase()}`);
    } catch (e) { toast(e.message, true); usersView(); }
  });
}
