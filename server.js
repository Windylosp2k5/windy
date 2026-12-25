const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const { randomUUID } = require('node:crypto');

const players = new Map();
const rooms = new Map();
const resultsFile = path.join(__dirname, 'results.json');
let results = [];
if (fs.existsSync(resultsFile)) results = JSON.parse(fs.readFileSync(resultsFile, 'utf8'));
const lines = [[0,1,2],[3,4,5],[6,7,8],[0,3,6],[1,4,7],[2,5,8],[0,4,8],[2,4,6]];

function reply(res, status, data) {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(data));
}
function roomView(room) {
  return { id: room.id, players: room.players.map(id => players.get(id).name), board: room.board, turn: room.turn, status: room.status, winner: room.winner };
}
function leave(id) {
  for (const [key, room] of rooms) {
    if (!room.players.includes(id)) continue;
    if (room.status === 'playing') { room.status = 'ended'; room.winner = null; }
    room.players = room.players.filter(p => p !== id);
    if (!room.players.length) rooms.delete(key);
  }
}
function leaderboard() {
  const scores = new Map();
  for (const result of results) if (result.winner) scores.set(result.winner, (scores.get(result.winner) || 0) + 1);
  return [...scores].map(([name, wins]) => ({ name, wins })).sort((a,b) => b.wins - a.wins || a.name.localeCompare(b.name));
}
function handle(route, body, res) {
  if (route === '/api/login') {
    const name = String(body.name || '').trim().slice(0, 24);
    if (!name) return reply(res, 400, { error: 'Nhập tên người chơi.' });
    const id = randomUUID();
    players.set(id, { name });
    return reply(res, 200, { id });
  }
  const id = body.id;
  if (!players.has(id)) return reply(res, 401, { error: 'Vui lòng đăng nhập lại.' });
  if (route === '/api/state') {
    const active = [...rooms.values()].find(r => r.players.includes(id));
    return reply(res, 200, { rooms: [...rooms.values()].filter(r => r.status === 'waiting').map(roomView), current: active ? { ...roomView(active), mySymbol: active.players[0] === id ? 'X' : 'O' } : null, ranking: leaderboard(), results: results.slice(-10).reverse() });
  }
  if (route === '/api/leave') { leave(id); return reply(res, 200, { ok: true }); }
  if (route === '/api/logout') { leave(id); players.delete(id); return reply(res, 200, { ok: true }); }
  const existing = [...rooms.values()].find(r => r.players.includes(id));
  if (route === '/api/create') {
    if (existing) return reply(res, 400, { error: 'Hãy rời phòng hiện tại trước.' });
    const key = randomUUID().slice(0, 8);
    rooms.set(key, { id: key, players: [id], board: Array(9).fill(''), turn: 'X', status: 'waiting', winner: null });
    return reply(res, 200, { ok: true });
  }
  if (route === '/api/join') {
    const room = rooms.get(String(body.room));
    if (existing || !room || room.status !== 'waiting' || room.players.length !== 1) return reply(res, 400, { error: 'Không thể tham gia phòng.' });
    room.players.push(id); room.status = 'playing';
    return reply(res, 200, { ok: true });
  }
  if (route === '/api/move') {
    const room = existing;
    const cell = body.cell;
    const symbol = room && room.players[0] === id ? 'X' : 'O';
    if (!room || room.status !== 'playing' || room.turn !== symbol || !Number.isInteger(cell) || cell < 0 || cell > 8 || room.board[cell]) return reply(res, 400, { error: 'Nước đi không hợp lệ.' });
    room.board[cell] = symbol;
    if (lines.some(line => line.every(i => room.board[i] === symbol))) {
      room.status = 'finished'; room.winner = players.get(id).name;
    } else if (room.board.every(Boolean)) room.status = 'finished';
    else room.turn = symbol === 'X' ? 'O' : 'X';
    if (room.status === 'finished') {
      results.push({ players: room.players.map(p => players.get(p).name), winner: room.winner, date: new Date().toISOString() });
      fs.writeFileSync(resultsFile, JSON.stringify(results, null, 2));
    }
    return reply(res, 200, { ok: true });
  }
  reply(res, 404, { error: 'Không tìm thấy chức năng.' });
}
const files = { '/': ['index.html', 'text/html'], '/style.css': ['style.css', 'text/css'], '/app.js': ['app.js', 'text/javascript'] };
http.createServer((req, res) => {
  const route = new URL(req.url, 'http://localhost').pathname;
  if (req.method === 'POST' && route.startsWith('/api/')) {
    let raw = '';
    req.on('data', chunk => { raw += chunk; if (raw.length > 10000) req.destroy(); });
    req.on('end', () => { try { handle(route, JSON.parse(raw), res); } catch { if (!res.headersSent) reply(res, 400, { error: 'Dữ liệu không hợp lệ.' }); } });
  } else if (req.method === 'GET' && files[route]) {
    const [file, type] = files[route];
    res.writeHead(200, { 'Content-Type': type + '; charset=utf-8' });
    fs.createReadStream(path.join(__dirname, file)).pipe(res);
  } else reply(res, 404, { error: 'Không tìm thấy.' });
}).listen(process.env.PORT || 3000, '0.0.0.0', () => console.log('Game đang chạy tại http://localhost:' + (process.env.PORT || 3000)));
