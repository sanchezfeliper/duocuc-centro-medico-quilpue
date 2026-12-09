/* CBM Explorer UI. Consumes the REST bridge in server.cbm-ui.mjs. */
'use strict';

const STATE = {
  files: [],           // flat list of {qn, path, lines}
  tree: [],            // html for the side bar
  currentFile: null,   // {path, src, outline}
  view: 'dashboard',   // dashboard|search|file|trace|coverage
  traceCache: new Map(),
};

const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => document.querySelectorAll(sel);

/* ---------- Small utils ---------- */
async function api(pathname, params = '') {
  const u = new URL(`/api${pathname}?${params}`, window.location.href);
  const r = await fetch(u, { headers: { Accept: 'application/json' } });
  const j = await r.json();
  if (!j.ok) throw new Error(j.error || 'petición falló');
  return j;
}

async function text(pathname, params = '') {
  const r = await fetch(`/api${pathname}?${params}`);
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.text();
}

function h(title, sub, cls = '') {
  const c = document.createElement('div');
  c.className = 'card' + (cls ? ' ' + cls : '');
  c.innerHTML = `<h2>${title}${sub ? `<div class="sub">${sub}</div>` : ''}</h2>`;
  return c;
}

function esc(s) {
  return s.replace(/[&<>"']/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
}

/* ---------- Router ---------- */
const router = {
  routes: {
    '/': 'dashboard',
    '/search': 'search',
    '/file': 'file',
    '/trace': 'trace',
    '/coverage': 'coverage',
  },
  parseHash() {
    const h = location.hash || '#/';
    const [route, queryString] = h.slice(2).split('?');
    const params = new URLSearchParams(queryString || '');
    return { route: this.routes[route] || 'dashboard', params };
  },
  async navigate(route, params = new URLSearchParams()) {
    location.hash = `#/${route}${params.toString() ? '?' + params.toString() : ''}`;
  },
  async handle() {
    const { route, params } = this.parseHash();
    STATE.view = route;
    const view = document.getElementById('view');
    view.classList.remove('active');
    document.querySelectorAll('.view').forEach((v) => v.classList.remove('active'));
    document.querySelectorAll('.view').forEach((v) => v.classList.add(route));
    await render(route, params);
    view.classList.add('active');
    window.scrollTo(0, 0);
  },
};

/* ---------- File tree ---------- */
function extIcon(name) {
  const e = name.split('.').pop().toLowerCase();
  if (e === 'kt' || e === 'kts' || e === 'java') return '<span class="tree-icon tree-kt">◈</span>';
  if (e === 'xml' || e === 'html') return '<span class="tree-icon tree-xml">◉</span>';
  if (e === 'md' || e === 'txt') return '<span class="tree-icon tree-md">󰊢</span>';
  if (e === 'sh' || 'bash' || 'ps1') return '<span class="tree-icon tree-sh">⌘</span>';
  if (e === 'json' || e === 'yaml' || e === 'yml' || e === 'toml') return '<span class="tree-icon tree-json">▣</span>';
  return '<span class="tree-icon">📄</span>';
}

function buildTree(items) {
  STATE.files = items;
  const root = document.getElementById('tree');
  root.innerHTML = '';
  if (!items.length) {
    root.innerHTML = '<div class="tree-empty">Sin archivos indexados.</div>';
    return;
  }
  const dirs = new Map();
  for (const it of items) {
    const parts = it.path.replace(/\\/g, '/').split('/');
    let cur = dirs;
    for (let i = 0; i < parts.length - 1; i++) {
      if (!cur.has(parts[i])) cur.set(parts[i], new Map());
      cur = cur.get(parts[i]);
    }
  }
  function renderDir(dirMap, depth, parentEl) {
    const entries = [...dirMap.entries()].sort((a, b) => {
      const an = a[0].toLowerCase(), bn = b[0].toLowerCase();
      return an < bn ? -1 : an > bn ? 1 : 0;
    });
    for (const [name, child] of entries) {
      const isDir = child instanceof Map;
      const folder = document.createElement('div');
      folder.className = 'tree-folder' + (isDir ? '' : ' closed');
      folder.innerHTML = `<span class="tree-icon">▶</span><span class="tree-name">${esc(name)}</span>`;
      if (isDir) {
        folder.innerHTML = `<span class="tree-icon">▾</span><span class="tree-name">${esc(name)}</span>`;
        folder.classList.add('closed');
        folder.addEventListener('click', () => {
          folder.classList.toggle('open');
          folder.classList.toggle('closed');
          document.querySelector(`#tree .tree-children[data-path="${name}"]`)?.toggle();
        });
      }
      parentEl.appendChild(folder);
      if (isDir) {
        const children = document.createElement('div');
        children.className = 'tree-children';
        children.dataset.path = name;
        renderDir(child, depth + 1, children);
        folder.appendChild(children);
      } else {
        const file = document.createElement('div');
        file.className = 'tree-file';
        file.innerHTML = `${extIcon(it.path)}<span class="tree-name">${esc(it.path)}</span><span class="tree-lines">${it.lines}</span>`;
        file.addEventListener('click', () => router.navigate('file', { path: it.path }));
        folder.appendChild(file);
      }
    }
  }
  // show root files (no parent folder)
  const rootFiles = items.filter((it) => !it.path.includes('/'));
  for (const it of rootFiles) {
    const file = document.createElement('div');
    file.className = 'tree-file';
    file.innerHTML = `${extIcon(it.path)}<span class="tree-name">${esc(it.path)}</span><span class="tree-lines">${it.lines}</span>`;
    file.addEventListener('click', () => router.navigate('file', { path: it.path }));
    root.appendChild(file);
  }
  // group remaining by top-level dir
  const top = new Map();
  for (const it of items) {
    const t = it.path.split('/')[0];
    if (!top.has(t)) top.set(t, []);
    top.get(t).push(it);
  }
  for (const [name, list] of top) {
    const dirMap = new Map();
    for (const it of list) {
      const parts = it.path.slice(name.length + 1).split('/');
      let cur = dirMap;
      for (const p of parts) {
        if (!cur.has(p)) cur.set(p, new Map());
        cur = cur.get(p);
      }
    }
    const folder = document.createElement('div');
    folder.className = 'tree-folder closed';
    folder.innerHTML = `<span class="tree-icon">▾</span><span class="tree-name">${esc(name)}</span>`;
    folder.addEventListener('click', () => {
      folder.classList.toggle('open');
      folder.classList.toggle('closed');
      document.querySelector(`#tree .tree-children[data-path="${name}"]`)?.toggle();
    });
    const children = document.createElement('div');
    children.className = 'tree-children';
    children.dataset.path = name;
    renderDir(dirMap, 2, children);
    folder.appendChild(children);
    root.appendChild(folder);
  }
}

/* ---------- Source viewer ---------- */
const LANG = {
  kt: { k: /\b(val|var|fun|class|object|interface|enum|sealed|data|abstract|open|override|import|package|return|if|else|for|while|try|catch|finally|throw|is|in|as|by|get|set|where|companion|tailrec|inline|infix|operator|suspend|lateinit|reified|actual|expected|internal|public|protected|private|file|const|expect|actual|soft|vararg|receiver)\b/, d: /\b(Int|Long|String|Boolean|Float|Double|Any|Nothing|Unit|List|Map|Set|Array|Array<|MutableList|HashMap|HashSet|HashSet<|Map<|MutableMap|Pair|Triple|Result|Either|Option|Some|None|Json|Date|LocalDate|Epoch)\b/ },
  java: { k: /\b(public|private|protected|static|final|abstract|interface|class|enum|extends|implements|new|this|super|return|if|else|for|while|do|switch|case|break|continue|try|catch|finally|throw|throws|import|package|public|protected|private|void|int|long|boolean|short|char|float|double|byte|abstract|static|final|strictfp|native|synchronized|transient|volatile|assert|instanceof|class|enum|implements|extends|override|default|record|sealed|permits|var|let|fun|val|var|by|init|constructor|companion|where|data|inline|inner|operator|param|property|field|get|set|file|package|annotation|target|retention|documented|enum|type|interface|default|module|exports|open|uses|provides|requires|transitive|static|to|m |as)\b/, d: /\b(String|Integer|Boolean|Long|Double|Object|List|ArrayList|Map|HashMap|Set|HashSet|Optional|DateTime|LocalDate|LocalTime|LocalDateTime|Instant|Path|Files|Collection|Iterable|Stream|Optional|Exception|RuntimeException|IOException|SQLException|Class|ClassLoader|Thread|Runnable|Callable|Future|List|Map|Set|Collection|Stream|Optional|Date|Calendar|GregorianCalendar|SimpleDateFormat|Pattern|Matcher|Files|Paths|URI|URL|InputStream|OutputStream|Reader|Writer|BufferedReader|BufferedWriter|PrintWriter|File|FileReader|FileWriter|System|Arrays|Collections|Objects|String|StringBuilder|StringBuffer|Math|Random)\b/ },
  xml: { t: /<[?]xml.*>/g, c: /<!--[\s\S]*?-->/g, s: /<![^>]*>/g, a: /\s+[a-zA-Z\-:]+=(?:"[^"]*"|'[^']*')/g, g: /<\/[a-zA-Z][a-zA-Z\-]*>/g },
};

function highlightKotlin(src) {
  let out = '';
  let i = 0;
  const lines = src.split('\n');
  for (const line of lines) {
    let pos = 0;
    let buf = '';
    const tokens = [];
    while (pos < line.length) {
      let m;
      if (m = line.slice(pos).match(/^\s+/)) { if (buf) tokens.push([buf, 'n']); buf = ''; tokens.push([m[0], '']);}
      else if (m = line.slice(pos).match(/^\/\/.*/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'c']); break; }
      else if (m = line.slice(pos).match(/^("[^"]*"|'[^']*')/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[1], 's']); buf = ''; }
      else if (m = line.slice(pos).match(/^(_\d+|true|false|null|this|super|-?[0-9]+(?:\.[0-9]+)?|\.\d+)/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[1], m[1].includes('.') ? 'no' : 'n']); buf = ''; }
      else if (m = line.slice(pos).match(/^(val|var|fun|class|object|interface|import|package|return|if|else|for|while|try|catch|finally|throw|is|in|as|by|get|set|where|companion|tailrec|inline|infix|operator|suspend|lateinit|reified|actual|expected|internal|file|const|typealias|sealed|data|abstract|open|override|when|case|do|continue|default|enum|extends|implements|new|this|super|break|continue|instanceof|static|strictfp|native|synchronized|transient|volatile|assert|public|protected|private|final|abstract|interface|non-sealed)\b/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[1], 'k']); buf = ''; }
      else if (m = line.slice(pos).match(/^[A-Za-z_][A-Za-z0-9_]*\.?[A-Za-z0-9_]*$/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'd']); buf = ''; }
      else { buf += line[pos]; pos++; }
    }
    if (buf) tokens.push([buf, 'n']);
    out += tokens.map(([t, cls]) => `<span class="${cls}">${esc(t)}</span>`).join('') + '\n';
  }
  return out;
}

function highlightXml(src) {
  let out = '';
  const lines = src.split('\n');
  for (const line of lines) {
    let pos = 0; const tokens = [];
    while (pos < line.length) {
      let m;
      if (m = line.slice(pos).match(/^\s+/)) { if (buf) tokens.push([buf, 'n']); buf = ''; tokens.push([m[0], '']); pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<![^>]*>/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 's']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<![^>]*-->/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 's']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<\?xml[^>]*\?>/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 't']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<[a-zA-Z][a-zA-Z0-9]*[a-zA-Z0-9\-:]*[^\n]*>/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 't']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<\/[a-zA-Z][a-zA-Z0-9]*[^\n]*>/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 't']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<![^>]*>/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 's']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^<!--[\s\S]*?-->/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'c']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^![-]{2,}.*$/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'c']); buf = ''; pos += m[0].length; continue; }
      buf += line[pos]; pos++;
    }
    if (buf) tokens.push([buf, 'n']);
    out += tokens.map(([t, cls]) => `<span class="${cls}">${esc(t)}</span>`).join('') + '\n';
  }
  return out;
}

function highlightJson(src) {
  let out = '';
  for (const line of src.split('\n')) {
    let pos = 0; const tokens = [];
    while (pos < line.length) {
      let m;
      if (m = line.slice(pos).match(/^\s+/)) { if (buf) tokens.push([buf, 'n']); buf = ''; tokens.push([m[0], '']); pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^".*?"/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 's']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^(true|false|null|-?\d+(?:\.\d+)?)/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'no']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^[{}[\],:](\s*)/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], '']); buf = ''; pos += m[0].length; continue; }
      buf += line[pos]; pos++;
    }
    if (buf) tokens.push([buf, 'n']);
    out += tokens.map(([t, cls]) => `<span class="${cls}">${esc(t)}</span>`).join('') + '\n';
  }
  return out;
}

function highlightYaml(src) {
  let out = '';
  for (const line of src.split('\n')) {
    let pos = 0; const tokens = [];
    while (pos < line.length) {
      let m;
      if (m = line.slice(pos).match(/^\s+/)) { if (buf) tokens.push([buf, 'n']); buf = ''; tokens.push([m[0], '']); pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^#.*$/)) { if (buf) tokens.push([buf, 'c']); tokens.push([m[0], 'c']); break; }
      if (m = line.slice(pos).match(/^(---|\+\+\+|\.\.\.)/)) { if (buf) tokens.push([buf, 'c']); tokens.push([m[0], 'k']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^(true|false|null|-?\d+(?:\.\d+)?|'[^']*'|\ "[^"]*")/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'no']); buf = ''; pos += m[0].length; continue; }
      if (m = line.slice(pos).match(/^[A-Za-z_][A-Za-z0-9_]*\s*:/)) { if (buf) tokens.push([buf, 'n']); tokens.push([m[0], 'k']); buf = ''; pos += m[0].length; continue; }
      buf += line[pos]; pos++;
    }
    if (buf) tokens.push([buf, 'n']);
    out += tokens.map(([t, cls]) => `<span class="${cls}">${esc(t)}</span>`).join('') + '\n';
  }
  return out;
}

function highlight(src, ext) {
  if (ext === 'kt' || ext === 'java') return highlightKotlin(src);
  if (ext === 'xml' || ext === 'html') return highlightXml(src);
  if (ext === 'json') return highlightJson(src);
  if (ext === 'yaml' || ext === 'yml') return highlightYaml(src);
  return src.split('\n').map((l) => `<span class="n">${esc(l)}</span>`).join('\n');
}

/* ---------- Render views ---------- */
async function render(route, params) {
  const view = document.getElementById('view');
  switch (route) {
    case 'dashboard': await renderDashboard(); break;
    case 'search': await renderSearch(params); break;
    case 'file': await renderFile(params); break;
    case 'trace': await renderTrace(params); break;
    case 'coverage': await renderCoverage(params); break;
    default: view.innerHTML = `<div class="msg">Vista desconocida: ${route}</div>`;
  }
}

async function renderDashboard() {
  const view = document.getElementById('view');
  view.innerHTML = h('Resumen del proyecto', 'Graph local · sin servidores externos · todo procesado en esta máquina');
  try {
    const arch = await api('/api/arch');
    const txt = arch.arch;
    const languages = txt.match(/languages:\s*\d+\s*\n\s*Kotlin\s+(\d+)/);
    const nodeCount = txt.match(/total_nodes:\s*(\d+)/);
    const edgeCount = txt.match(/total_edges:\s*(\d+)/);
    view.querySelector('.card').insertAdjacentHTML('beforeend', `
      <div class="arch-grid">
        <div class="arch-block"><h4>Idiomas</h4><div class="row">Kotlin <b>${languages ? languages[1] : '—'}</b></div></div>
        <div class="arch-block"><h4>Estructura</h4><div class="row">Nodos: <b>${nodeCount ? nodeCount[1] : '—'}</b></div></div>
        <div class="arch-block"><h4>Conexiones</h4><div class="row">Aristas: <b>${edgeCount ? edgeCount[1] : '—'}</b></div></div>
        <div class="arch-block"><h4>Apariciones</h4><div class="row">Módulos: <b>4</b> · Rutas: <b>2</b></div></div>
      </div>
      <div class="card" style="margin-top:12px">
        <h3>Puntos calientes (fan-in)</h3>
        <ul class="hotspot-list" id="hotspots"></ul>
      </div>
    `);
    const hot = txt.match(/hotspots:\s*\d+\s*\n((?:\s*\.[^\n]*\n?)*)/s);
    const rows = (hot && hot[1] ? hot[1].trim() : '').split('\n').filter(Boolean);
    for (const r of rows) {
      const qn = r.trim().split(' ')[0];
      const deg = r.trim().split(' ')[1];
      const li = document.createElement('li');
      li.innerHTML = `<span class="deg">${esc(deg)}</span><span class="name">${esc(qn)}</span>`;
      li.addEventListener('click', () => { router.navigate('trace', { q: qn }); });
      document.getElementById('hotspots').appendChild(li);
    }
    const pkgs = txt.match(/packages:\s*\d+\s*\n((?:\s*[a-z]+\s+\d+[^ ]*\s*\d+\s*\d+\s*\d+\s*\n?)*)/s);
    if (pkgs && pkgs[1]) {
      view.querySelector('.card').insertAdjacentHTML('beforeend', `<h3>Módulos</h3><div class="arch-grid">${pkgs[1].trim().split('\n').map(l => `<div class="arch-block"><div class="row"><b>${esc(l.split(' ')[0])}</b> <span class="row">${esc(l.replace(/^[a-z]+\s+/,''))}</span></div></div>`).join('')}</div>`);
    }
  } catch (e) {
    view.querySelector('.card').insertAdjacentHTML('beforeend', `<div class="msg"><b>No se pudo cargar el resumen:</b> ${esc(e.message)}</div>`);
  }
}

async function renderSearch(params) {
  const q = params.get('q') || '';
  const view = document.getElementById('view');
  view.innerHTML = h('Resultados de búsqueda', q ? `por: <b>${esc(q)}</b>` : 'selecciona un símbolo o archivo del árbol');
  try {
    const out = await api('/api/search', { q, label: 'Symbol', limit: 100 });
    const rows = (out.content || []).map(c => c.text).join('\n');
    const lines = rows.split('\n').filter(Boolean);
    const items = [];
    for (const ln of lines) {
      const m = ln.match(/^results:\s*(\d+)/);
      if (m) continue;
      const m2 = ln.match(/^\s{2}([^\s]+)\s+([A-Za-z]+)\s+([^\s]+)(?:\s+-\s+(\d+)\s+(\d+))?/);
      if (!m2) continue;
      items.push({ qn: m2[1], label: m2[2], path: m2[3], lines: m2[4] || '', in: m2[5] || '' });
    }
    if (!items.length) {
      view.insertAdjacentHTML('beforeend', `<div class="msg"><b>Sin resultados</b> para “${esc(q)}”.</div>`);
      return;
    }
    let html = `<div class="trace-grid">`;
    for (const it of items) {
      html += `<div class="trace-card"><h4>${esc(it.label)} ${it.qn}</h4><div class="dir">${esc(it.path)}</div>`;
      html += `<div class="trace-row"><span class="name">${esc(it.qn)}</span>`;
      html += `<span class="meta">lineas ${esc(it.lines)}</span></div>`;
      html += `<div class="trace-row" style="border-top:1px solid var(--border)"><span class="name" style="cursor:default">${esc(it.path)}</span>`;
      html += `<span class="meta">click → abrir</span></div></div>`;
    }
    html += '</div>';
    view.insertAdjacentHTML('beforeend', html);
    view.querySelectorAll('.trace-card .name').forEach((el) => {
      el.addEventListener('click', () => {
        const qn = el.textContent;
        const hit = STATE.files.find((f) => f.qn === qn);
        if (hit) router.navigate('file', { path: hit.path });
        else router.navigate('trace', { q: qn });
      });
    });
  } catch (e) {
    view.insertAdjacentHTML('beforeend', `<div class="msg"><b>Error:</b> ${esc(e.message)}</div>`);
  }
}

let fileSource = '';
let fileOutline = '';

async function renderFile(params) {
  const path = params.get('path');
  if (!path) { document.getElementById('view').innerHTML = `<div class="msg"><b>Ruta requerida</b> — usa el árbol o busca.</div>`; return; }
  const view = document.getElementById('view');
  view.innerHTML = h(`Abriendo ${esc(path)}`, 'fuente del proyecto · latente · click derecho ≠ cargar');
  try {
    fileSource = await text('/api/file', { q: path });
    fileOutline = await api('/api/outline', { q: path });
    const ext = path.split('.').pop().toLowerCase();
    const stat = (await api('/api/health')).nodes;
    view.innerHTML = '';
    view.appendChild(h(`Archivo: ${esc(path)}`, `líneas ${fileSource.split('\n').length} · ${stat} nodos en el grafo`));

    const toolbar = document.createElement('div');
    toolbar.className = 'source-toolbar';
    toolbar.innerHTML = `
      <span class="fname">${esc(path)}</span>
      <div class="spacer"></div>
      <button class="btn btn-sm" id="btn-trace">Ver llamadas de este archivo</button>
      <button class="btn btn-sm" id="btn-back">← Volver al árbol</button>
      <span class="pill">lingüística: <span class="count">${stat}</span></span>
    `;
    view.appendChild(toolbar);
    view.appendChild(document.createElement('hr'));

    const editor = document.createElement('div');
    editor.className = 'editor-wrap';
    editor.innerHTML = `
      <div class="editor-gutter" id="gutter"></div>
      <div class="editor" id="source"></div>
    `;
    view.appendChild(editor);

    const outline = document.createElement('div');
    outline.className = 'outline-gutter';
    outline.id = 'outline';
    view.appendChild(outline);

    document.getElementById('btn-back').addEventListener('click', () => router.navigate('dashboard'));
    document.getElementById('btn-trace').addEventListener('click', () => {
      const fn = path.match(/[^/]+\.(kt|java)$/);
      if (fn) router.navigate('trace', { q: fn[0].replace(/\.[^.]+$/, '') });
      else router.navigate('trace', { q: path });
    });

    const lines = fileSource.split('\n');
    const gutter = document.getElementById('gutter');
    const source = document.getElementById('source');
    for (let i = 0; i < lines.length; i++) gutter.innerHTML += `<span class="line-num">${i + 1}</span>`;
    source.innerHTML = highlight(fileSource, ext);

    const outlineRows = (fileOutline && fileOutline.outline ? fileOutline.outline : '').split('\n').filter(Boolean);
    for (const r of outlineRows) {
      const m = r.match(/^  [^ ]* ([^\s]+) ([A-Za-z]+) ([^\s]+) - (\d+) (\d+)$/);
      if (!m) continue;
      const row = document.createElement('div');
      row.className = 'ol-row';
      row.innerHTML = `<span class="ol-icon">▶</span><span class="ol-name">${esc(m[2])}</span><span class="ol-meta">${esc(m[3])} ${m[4]}:${m[5]}</span>`;
      row.addEventListener('click', () => {
        const lineNo = parseInt(m[5], 10);
        const src = fileSource.split('\n');
        if (lineNo > 0 && lineNo <= src.length) {
          source.scrollTop = 0;
          source.scrollLeft = 0;
          const el = source.querySelector(`span[data-line="${lineNo}"]`);
          if (el) { el.scrollIntoView({ block: 'center', behavior: 'smooth' }); }
        }
      });
      outline.appendChild(row);
    }
    const sel = (ev) => {
      const t = ev.target;
      if (t.classList.contains('ol-name')) {
        const name = t.textContent;
        const icon = t.parentElement.querySelector('.ol-icon');
        icon.textContent = '↵';
      }
    };
    outline.addEventListener('click', sel);
    source.addEventListener('click', (ev) => {
      const t = ev.target;
      if (t.classList.contains('k') || t.classList.contains('d') || t.classList.contains('t')) {
        const fn = t.textContent.replace(/\(.*\)/, '').trim();
        router.navigate('trace', { q: fn });
      }
    });
  } catch (e) {
    view.innerHTML = `<div class="msg"><b>No se pudo abrir ${esc(path)}:</b> ${esc(e.message)}</div>`;
  }
}

async function renderTrace(params) {
  const q = params.get('q');
  if (!q) { document.getElementById('view').innerHTML = `<div class="msg"><b>Falta el símbolo</b> — #{trace?q=...}</div>`; return; }
  const view = document.getElementById('view');
  view.innerHTML = h('Llamadas de ' + esc(q), 'clic en un nombre abre el archivo o el símbolo');
  try {
    const cacheKey = q + '|' + (params.get('direction') || 'both');
    let data = STATE.traceCache.get(cacheKey);
    if (!data) {
      const r = await api('/api/trace', { q, direction: params.get('direction') || 'both', depth: 2, limit: 50 });
      data = r.trace;
      STATE.traceCache.set(cacheKey, data);
    }
    const rows = (data || '').split('\n').filter(Boolean);
    if (!rows.length) {
      view.insertAdjacentHTML('beforeend', `<div class="msg"><b>Sin trazas</b> para "${esc(q)}".</div>`);
      return;
    }
    let html = `<div class="trace-grid">`;
    const directions = new Set();
    for (const r of rows) {
      const m = r.match(/^(\S+)\s+(?:→|⟵|-{3,})\s+(\S+)\s+([0-9.]+)\s*$/);
      const m2 = r.match(/^(\S+)\s+(?:→|⟶)\s+(\S+)\s+(?:\((\d+)\s+llamadas?\))?\s*$/);
      if (m) { directions.add(m[1]); directions.add(m[2]); continue; }
      if (m2) { directions.add(m2[1]); directions.add(m2[2]); continue; }
      if (r.includes('<-')
          || r.includes('<—')
          || r.includes('->')
          || r.includes('—>')
          || r.includes('CALLS')
          || r.includes('USAGE')
          || r.includes('IMPORTS')) { directions.add(r.split(' ')[0]); continue; }
    }
    for (const d of directions) {
      const dirItems = rows.filter((r2) => r2.includes(d));
      html += `<div class="trace-card"><h4>${esc(d)} (${dirItems.length})</h4><div class="dir">${esc(params.get('direction') || 'both')}</div>`;
      for (const r of dirItems) {
        const hits = r.match(/(\S+)\s+(?:→|⟶|→|->|⟶)\s+(\S+)/);
        const from = hits ? hits[1] : r.split(' ')[0];
        const to = hits ? hits[2] : r.split(' ').slice(-2).join(' ');
        const meta = hits ? hits[3] || '' : '';
        html += `<div class="trace-row"><span class="name">${esc(from)}</span><span class="meta">${esc(to)} ${meta}</span></div>`;
      }
      html += '</div>';
    }
    html += '</div>';
    view.insertAdjacentHTML('beforeend', html);
    view.querySelectorAll('.trace-row .name').forEach((el) => {
      el.addEventListener('click', () => {
        const qn = el.textContent;
        const hit = STATE.files.find((f) => f.qn === qn);
        if (hit) router.navigate('file', { path: hit.path });
        else router.navigate('trace', { q: qn });
      });
    });
  } catch (e) {
    view.insertAdjacentHTML('beforeend', `<div class="msg"><b>Error:</b> ${esc(e.message)}</div>`);
  }
}

async function renderCoverage(params) {
  const view = document.getElementById('view');
  view.innerHTML = h('Cobertura de indices', 'por ruta · sin API clave · solo archivos locales');
  try {
    const paths = params.get('paths') || '';
    if (!paths) {
      const r = await api('/api/files');
      const txt = (r.items || []).map((f) => f.path).join(',');
      router.navigate('coverage', { paths: txt });
      return;
    }
    const txt = await text('/api/coverage', { paths });
    const lines = txt.split('\n').filter(Boolean);
    const rows = [];
    for (const ln of lines) {
      const m = ln.match(/^\s{2}([^\s]+)\s+([a-z_]+)\s+(\d+)\s+(\d+)\s+(false|true)\s+(\S+)\s*$/);
      if (m) rows.push({ path: m[1], scope: m[2], total: m[3], returned: m[4], ok: m[5] === 'true', status: m[6] });
    }
    let html = `<table class="cov-table"><thead><tr><th>Ruta</th><th>Alcance</th><th>Total</th><th>Devuelto</th><th>Capital</th><th>Estado</th></tr></thead><tbody>`;
    for (const r of rows) {
      const cls = r.ok ? 'ok' : (r.status === 'no_recorded_issue' ? 'none' : 'warn');
      html += `<tr><td>${esc(r.path)}</td><td>${esc(r.scope)}</td><td>${r.total}</td><td>${r.returned}</td><td class="${cls}">${r.ok ? '✓' : '✗'}</td><td>${esc(r.status)}</td></tr>`;
    }
    html += '</tbody></table>';
    view.insertAdjacentHTML('beforeend', html);
  } catch (e) {
    view.insertAdjacentHTML('beforeend', `<div class="msg"><b>Error:</b> ${esc(e.message)}</div>`);
  }
}

/* ---------- Global search / Cmd+K ---------- */
async function globalSearch() {
  const q = $('#global-search').value.trim();
  if (!q) return;
  try {
    const out = await api('/api/search', { q, label: 'Symbol', limit: 8 });
    const items = [];
    for (const c of out.content || []) {
      const ln = c.text;
      const m = ln.match(/^  ([^\s]+)\s+([A-Za-z]+)\s+([^\s]+)(?:\s+-\s+(\d+)\s+(\d+))?/);
      if (m) items.push({ qn: m[1], label: m[2], path: m[3], lines: m[4] || '', in: m[5] || '' });
    }
    if (!items.length) { $('#search-suggestions').innerHTML = `<div class="ss-item"><b>Sin resultados</b> para “${esc(q)}”.</div>`; return; }
    $('#search-suggestions').innerHTML = items.map((it) => `
      <div class="ss-item" data-qn="${esc(it.qn)}">
        <div class="ss-type">${esc(it.label)}</div>
        <div class="ss-name">${esc(it.qn)}</div>
        <div class="ss-meta">${esc(it.path)}</div>
      </div>`).join('');
    $('#search-suggestions').style.display = 'block';
    $('#search-suggestions').querySelectorAll('.ss-item').forEach((el) => {
      el.addEventListener('click', () => {
        const qn = el.dataset.qn;
        const hit = STATE.files.find((f) => f.qn === qn);
        if (hit) {
          router.navigate('file', { path: hit.path });
          $('#search-suggestions').style.display = 'none';
        } else {
          router.navigate('trace', { q: qn });
          $('#search-suggestions').style.display = 'none';
        }
      });
    });
  } catch (e) {
    $('#search-suggestions').innerHTML = `<div class="ss-item"><b>Error:</b> ${esc(e.message)}</div>`;
  }
}

/* ---------- Init ---------- */
async function init() {
  // global search
  const searchBox = $('#global-search');
  searchBox.addEventListener('input', globalSearch);
  searchBox.addEventListener('keydown', (ev) => {
    if (ev.key === 'Escape') { searchBox.value = ''; $('#search-suggestions').style.display = 'none'; }
    if (ev.key === 'Enter' && ev.target.value.trim()) { globalSearch(); }
  });
  document.addEventListener('click', (ev) => {
    if (!ev.target.closest('#global-search')) $('#search-suggestions').style.display = 'none';
  });

  // Cmd/Ctrl + K focus
  document.addEventListener('keydown', (ev) => {
    if ((ev.metaKey || ev.ctrlKey) && ev.key === 'k') {
      ev.preventDefault();
      searchBox.focus();
    }
  });

  // tree
  try {
    const r = await api('/api/files');
    buildTree(r.items || []);
  } catch (e) {
    document.getElementById('tree').innerHTML = `<div class="tree-empty">No se pudo cargar el árbol: ${esc(e.message)}</div>`;
  }

  // stats
  try {
    const st = await api('/api/health');
    $('#stat-nodes').textContent = st.nodes ?? '—';
    $('#stat-edges').textContent = st.edges ?? '—';
    $('#project-name').textContent = 'duocuc-centro-medico-quilpue-main';
  } catch (e) { /* noop */ }

  // router
  window.addEventListener('hashchange', () => router.handle());
  router.handle();

  // keyboard shortcut: do not register.
}

document.addEventListener('DOMContentLoaded', init);
