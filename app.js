const el = id => document.getElementById(id);
let session = JSON.parse(sessionStorage.getItem('gameSession') || 'null');
let current = null;
let refreshing = false;
function error(message = '') { el('error').textContent = message; }
async function api(action, data = {}) {
  const response = await fetch('/api/' + action, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ ...data, id: session?.id }) });
  const value = await response.json();
  if (!response.ok) throw new Error(value.error || 'Có lỗi xảy ra.');
  return value;
}
function setSession(value) {
  session = value;
  if (value) sessionStorage.setItem('gameSession', JSON.stringify(value));
  else sessionStorage.removeItem('gameSession');
  el('login').hidden = !!value; el('game').hidden = !value;
  if (value) el('identity').textContent = 'Người chơi: ' + value.name;
}
function row(container, text) {
  const item = document.createElement('div'); item.className = 'row'; item.textContent = text; container.append(item); return item;
}
async function action(name, data) {
  try { error(); await api(name, data); await refresh(); } catch (e) { error(e.message); }
}
function render(state) {
  current = state.current;
  el('lobby').hidden = !!current; el('match').hidden = !current;
  const rooms = el('rooms'); rooms.replaceChildren();
  if (!state.rooms.length) row(rooms, 'Chưa có phòng nào.');
  for (const room of state.rooms) {
    const item = row(rooms, ''); item.classList.add('room');
    const label = document.createElement('span'); label.textContent = room.players[0] + ' · ' + room.id;
    const button = document.createElement('button'); button.textContent = 'Tham gia'; button.onclick = () => action('join', { room: room.id });
    item.append(label, button);
  }
  const ranking = el('ranking'); ranking.replaceChildren();
  if (!state.ranking.length) row(ranking, 'Chưa có người thắng.');
  state.ranking.forEach((p, i) => row(ranking, `${i + 1}. ${p.name} · ${p.wins} thắng`));
  const history = el('history'); history.replaceChildren();
  if (!state.results.length) row(history, 'Chưa có kết quả.');
  state.results.forEach(r => row(history, r.players.join(' / ') + ' · ' + (r.winner ? r.winner + ' thắng' : 'Hòa')));
  if (!current) return;
  el('roomId').textContent = 'Mã phòng: ' + current.id;
  const mySymbol = current.mySymbol;
  let status = 'Đang chờ người chơi thứ hai…';
  if (current.status === 'playing') status = `Bạn là ${mySymbol} · ` + (current.turn === mySymbol ? 'Đến lượt bạn' : 'Đợi đối thủ');
  if (current.status === 'finished') status = current.winner ? current.winner + ' thắng!' : 'Hòa!';
  if (current.status === 'ended') status = 'Đối thủ đã rời phòng.';
  el('status').textContent = status;
  const board = el('board'); board.replaceChildren();
  current.board.forEach((value, index) => {
    const button = document.createElement('button'); button.textContent = value; button.className = value === 'O' ? 'o' : '';
    button.setAttribute('aria-label', 'Ô ' + (index + 1));
    button.disabled = !!value || current.status !== 'playing' || current.turn !== mySymbol;
    button.onclick = () => action('move', { cell: index }); board.append(button);
  });
}
async function refresh() {
  if (!session || refreshing) return;
  refreshing = true;
  const active = session;
  try { const state = await api('state'); if (session === active) render(state); }
  catch (e) { if (session === active) { error(e.message); if (e.message.includes('đăng nhập lại')) setSession(null); } }
  finally { refreshing = false; }
}
el('loginForm').onsubmit = async event => {
  event.preventDefault();
  try { error(); const name = el('name').value.trim(); const result = await api('login', { name }); setSession({ id: result.id, name }); await refresh(); }
  catch (e) { error(e.message); }
};
el('create').onclick = () => action('create');
el('leave').onclick = () => action('leave');
el('logout').onclick = async () => {
  try { await api('logout'); } catch (e) { error(e.message); }
  setSession(null);
};
setSession(session); refresh(); setInterval(refresh, 1000);
