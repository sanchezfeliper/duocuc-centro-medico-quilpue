// CBM UI bridge — runs the local codebase-memory-mcp MCP server (stdio) and exposes
// a small REST API for the code explorer UI.
// Usage: node server.cbm-ui.mjs [port]  (default 8801)
import { spawn } from 'node:child_process';
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const PORT = process.argv[2] || '8801';
const CBM_BIN = 'C:/Users/Felipe/AppData/Local/Programs/codebase-memory-mcp/codebase-memory-mcp.exe';
const PROJ = 'duocuc-salud';
const PROJ_ROOT = 'C:/Users/Felipe/Downloads/duocuc-centro-medico-quilpue-main';
const UI_DIR = path.resolve(import.meta.dirname, 'cbm-ui');

// ---- MCP stdio client (single persistent connection, serialized) ----
const proc = spawn(CBM_BIN, [], { stdio: ['pipe', 'pipe', 'pipe'] });
let mbuf = '';
let initialized = false;
const mqueue = Promise.resolve();

function msend(method, params) {
  return new Promise((resolve, reject) => {
    const id = 'm' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6);
    const msg = JSON.stringify({ jsonrpc: '2.0', id, method, arguments: params });
    let done = false;
    const onData = (d) => {
      mbuf += d;
      try {
        const lines = mbuf.split('\n');
        mbuf = lines.pop() || '';
        for (const line of lines) {
          if (!line.trim()) continue;
          const j = JSON.parse(line);
          if (j.id === id) {
            done = true;
            if (j.error) reject(new Error('mcp ' + method + ': ' + JSON.stringify(j.error)));
            else resolve(j.result);
          }
        }
      } catch (e) {
        // partial line
      }
    };
    proc.stdout.on('data', onData);
    proc.stdin.write(msg + '\n');
  });
}

async function mready() {
  if (initialized) return;
  const res = await msend('initialize', {
    protocolVersion: '2024-11-05',
    capabilities: {},
    clientInfo: { name: 'cbm-ui-bridge', version: '0.1.0' },
  });
  if (res.error) throw new Error('MCP initialize failed: ' + JSON.stringify(res.error));
  initialized = true;
}

// Serialize all calls on a single connection. Methods are MCP tool calls:
// { name, arguments } over tools/call.
const mTool = (name, params) =>
  mqueue = mqueue.then(() => msend('tools/call', { name, arguments: params }));

async function mready() {
  if (initialized) return;
  const res = await msend('initialize', {
    protocolVersion: '2024-11-05',
    capabilities: {},
    clientInfo: { name: 'cbm-ui-bridge', version: '0.1.0' },
  });
  if (res.error) throw new Error('MCP initialize failed: ' + JSON.stringify(res.error));
  initialized = true;
}

async function mcall(method, params) {
  return mTool(method, params);
}

// ---- Helpers ----
async function listProjects() {
  const r = await mcall('list_projects', { detail: 'stats', limit: 50 });
  return (r?.content ?? []).map((c) => ({ text: c.text })).pop()?.text;
}

async function searchGraph(params) {
  const r = await mcall('search_graph', { project: PROJ, ...params });
  return r;
}

async function snippet(qn) {
  const r = await mcall('get_code_snippet', { project: PROJ, qualified_name: qn, source_mode: 'full' });
  return r;
}

async function outline(filePath) {
  const r = await mcall('get_file_outline', { project: PROJ, file_path: filePath, limit: 200 });
  return r;
}

async function tracePath(fn, direction = 'both', depth = 2, limit = 100) {
  const r = await mcall('trace_path', { project: PROJ, function_name: fn, direction, depth, limit });
  return r;
}

async function arch(aspects = 'overview,languages,packages,entry_points,hotspots,clusters') {
  const r = await mcall('get_architecture', { project: PROJ, aspects: aspects.split(',').join(',') });
  return r;
}

async function coverage(paths) {
  const r = await mcall('check_index_coverage', { project: PROJ, paths: paths.split(','), scopes: ['source'] });
  return r;
}

async function files() {
  const r = await mcall('search_graph', { project: PROJ, label: 'File', name_pattern: '.*', limit: 2000 });
  return r;
}

// ---- HTTP server ----
const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const p = url.pathname;

  try {
    if (p === '/api/health') {
      const st = await mcall('index_status', { project: PROJ });
      const text = (st?.content ?? []).find((c) => c.text.includes('nodes')).text ?? '';
      const nodes = (text.match(/nodes\s*(\d+)/) || [])[1];
      const edges = (text.match(/edges\s*(\d+)/) || [])[1];
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ ok: true, project: PROJ, root: PROJ_ROOT, nodes: nodes ?? null, edges: edges ?? null, indexedAt: (st?.content ?? []).find((c) => c.text.includes('indexed_at'))?.text ?? '' }));
    }

    if (p === '/api/projects') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify(await listProjects()));
    }

    if (p === '/api/search') {
      const q = url.searchParams.get('q') || '';
      const label = url.searchParams.get('label') || (q ? 'Symbol' : '');
      const limit = Math.min(parseInt(url.searchParams.get('limit') || '50', 10), 500);
      const out = await searchGraph({ name_pattern: q ? '.*' : '.*', label, limit, query: q || undefined });
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify(await formatSearchResult(out, q)));
    }

    if (p === '/api/files') {
      const r = await files();
      const rows = (r?.content ?? []).map((c) => c.text).join('\n');
      const lines = rows.split('\n').filter(Boolean);
      const items = [];
      for (const ln of lines) {
        const m = ln.match(/^  [^ ]* ([^\s]+) File ([^\s]+) - (\d+) (\d+)$/);
        if (m) items.push({ qn: m[1], label: 'File', path: m[2], lines: parseInt(m[3]) || 0 });
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ items, total: items.length }));
    }

    if (p === '/api/snippet') {
      const qn = url.searchParams.get('q');
      if (!qn) throw new Error('missing q (qualified_name)');
      const r = await snippet(qn);
      const txt = (r?.content ?? []).map((c) => c.text).join('\n');
      const m = txt.match(/^source:\s*\|?\n(.*)/s);
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ ok: true, qn, source: m ? m[1].replace(/^ {4}/gm, '') : '', callers: 0, callees: 0 }));
    }

    if (p === '/api/outline') {
      const fp = url.searchParams.get('q');
      if (!fp) throw new Error('missing q (file_path)');
      const r = await outline(fp);
      const txt = (r?.content ?? []).map((c) => c.text).join('\n');
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ ok: true, outline: txt }));
    }

    if (p === '/api/trace') {
      const q = url.searchParams.get('q');
      const direction = url.searchParams.get('direction') || 'both';
      const depth = Math.min(parseInt(url.searchParams.get('depth') || '2', 10), 15);
      const limit = Math.min(parseInt(url.searchParams.get('limit') || '100', 10), 5000);
      const r = await tracePath(q, direction, depth, limit);
      const txt = (r?.content ?? []).map((c) => c.text).join('\n');
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ ok: true, direction, depth, limit, trace: txt }));
    }

    if (p === '/api/arch') {
      const aspects = url.searchParams.get('aspects') || 'overview,languages,packages,entry_points,hotspots,clusters';
      const r = await arch(aspects);
      const txt = (r?.content ?? []).map((c) => c.text).join('\n');
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ ok: true, arch: txt }));
    }

    if (p === '/api/coverage') {
      const paths = url.searchParams.get('paths') || '';
      const r = await coverage(paths);
      const txt = (r?.content ?? []).map((c) => c.text).join('\n');
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ ok: true, coverage: txt }));
    }

    if (p === '/api/file') {
      const fp = url.searchParams.get('q');
      if (!fp) throw new Error('missing q');
      const rel = fp.replace(/\\/g, '/');
      const full = path.resolve(PROJ_ROOT, rel);
      if (!full.startsWith(PROJ_ROOT)) throw new Error('path escapes project');
      const st = fs.statSync(full);
      if (!st.isFile()) throw new Error('not a file');
      const src = fs.readFileSync(full, 'utf8');
      res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
      return res.end(src);
    }

    if (p === '/api/line') {
      const fp = url.searchParams.get('q');
      const line = parseInt(url.searchParams.get('line') || '1', 10);
      if (!fp) throw new Error('missing q');
      const rel = fp.replace(/\\/g, '/');
      const full = path.resolve(PROJ_ROOT, rel);
      if (!full.startsWith(PROJ_ROOT)) throw new Error('path escapes project');
      const st = fs.statSync(full);
      if (!st.isFile()) throw new Error('not a file');
      const src = fs.readFileSync(full, 'utf8').split('\n');
      const start = Math.max(0, line - 1);
      const end = Math.min(src.length, start + 49);
      const out = { file: rel, total: src.length, lines: src.slice(start, end).map((l, i) => start + i + 1 + ':' + l) };
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify(out));
    }

    // Static UI
    let filePath = path.normalize(p === '/' ? '/cbm-ui/index.html' : p);
    if (!filePath.startsWith(UI_DIR)) filePath = path.join(UI_DIR, 'index.html');
    const ext = path.extname(filePath);
    const map = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript', '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon', '.webp': 'image/webp', '.json': 'application/json' };
    res.writeHead(200, { 'Content-Type': (map[ext] || 'application/octet-stream') });
    res.end(fs.readFileSync(filePath));
  } catch (e) {
    res.writeHead(500, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ ok: false, error: e.message }));
  }
});

server.listen(PORT, () => {
  console.log(`CBM UI bridge on http://localhost:${PORT}  (project: ${PROJ}, ui: ${UI_DIR})`);
});
