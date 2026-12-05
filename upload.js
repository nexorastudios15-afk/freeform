// Pakai: node upload.js   (Node 18+, tanpa dependensi)
const fs = require('fs'), path = require('path');
const rl = require('readline').createInterface({ input: process.stdin, output: process.stdout });
const ask = q => new Promise(r => rl.question(q, a => r(a.trim())));
let token;
async function api(url, method = 'GET', body) {
  const res = await fetch('https://api.github.com' + url, {
    method, body: body && JSON.stringify(body),
    headers: { Authorization: 'Bearer ' + token, Accept: 'application/vnd.github+json' }
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw Object.assign(new Error(`${res.status} ${data.message}`), { status: res.status });
  return data;
}
const SKIP = new Set(['.git', 'build', '.gradle', 'node_modules']);
const walk = dir => fs.readdirSync(dir, { withFileTypes: true }).flatMap(e =>
  SKIP.has(e.name) || e.name.endsWith('.zip') ? [] :
  e.isDirectory() ? walk(path.join(dir, e.name)) : [path.join(dir, e.name)]);
(async () => {
  token = process.env.GITHUB_TOKEN || await ask('Token GitHub (scope repo + workflow): ');
  const name = await ask('Nama repo [SmartPanel]: ') || 'SmartPanel';
  const user = (await api('/user')).login, repo = `/repos/${user}/${name}`;
  try { await api(repo); }
  catch (e) {
    if (e.status !== 404) throw e;
    await api('/user/repos', 'POST', { name, auto_init: true });
    await new Promise(r => setTimeout(r, 3000));
  }
  const branch = (await api(repo)).default_branch;
  const head = (await api(`${repo}/git/ref/heads/${branch}`)).object.sha;
  const tree = [];
  for (const f of walk(__dirname)) {
    const blob = await api(`${repo}/git/blobs`, 'POST', { content: fs.readFileSync(f).toString('base64'), encoding: 'base64' });
    const p = path.relative(__dirname, f).split(path.sep).join('/');
    tree.push({ path: p, mode: '100644', type: 'blob', sha: blob.sha });
    console.log('+', p);
  }
  const t = await api(`${repo}/git/trees`, 'POST', { tree });
  const c = await api(`${repo}/git/commits`, 'POST', { message: 'Smart Panel', tree: t.sha, parents: [head] });
  await api(`${repo}/git/refs/heads/${branch}`, 'PATCH', { sha: c.sha });
  console.log(`\nSelesai. Cek build: https://github.com/${user}/${name}/actions`);
})().catch(e => console.error('Gagal:', e.message)).finally(() => rl.close());
