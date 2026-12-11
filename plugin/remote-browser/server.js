'use strict';
// Small Node.js gateway: serves the tablet plugin and injects the existing API token
// server-side. The master token is never sent to the tablet/browser JavaScript.
const http = require('http');
const fs = require('fs');
const path = require('path');

const HOST = process.env.INFOAND_BROWSER_PLUGIN_HOST || '127.0.0.1';
const PORT = Number(process.env.INFOAND_BROWSER_PLUGIN_PORT || 3461);
const API_ORIGIN = process.env.INFOAND_BROWSER_API_ORIGIN || 'http://127.0.0.1:3460';
const API_TOKEN = process.env.INFOAND_BROWSER_API_TOKEN || '';
const ALLOWED_IPS = new Set((process.env.INFOAND_BROWSER_PLUGIN_ALLOWED_IPS || '')
  .split(',').map(s => s.trim()).filter(Boolean));
const PAGE = path.join(__dirname, 'index.html');
const PREFIX = '/browser-plugin-api';

if (!API_TOKEN) throw new Error('INFOAND_BROWSER_API_TOKEN não configurado.');
if (!ALLOWED_IPS.size) throw new Error('Configure INFOAND_BROWSER_PLUGIN_ALLOWED_IPS antes de iniciar.');

const allowedRoutes = new Set([
  '/api/browser/navigate', '/api/browser/screenshot', '/api/browser/state',
  '/api/browser/click', '/api/browser/scroll', '/api/browser/touch',
  '/api/browser/key', '/api/browser/text', '/api/browser/back',
  '/api/browser/reload', '/api/browser/forward'
]);

function send(res, code, body, type='application/json; charset=utf-8') {
  res.writeHead(code, {'Content-Type':type,'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'});
  res.end(body);
}
function clientIp(req) {
  // Nginx must overwrite X-Real-IP with $remote_addr; gateway only listens on loopback.
  return String(req.headers['x-real-ip'] || '').replace(/^::ffff:/, '');
}
function readBody(req) {
  return new Promise((resolve,reject)=>{
    let data=''; req.on('data',chunk=>{data+=chunk;if(data.length>65536){reject(new Error('Body muito grande'));req.destroy();}});
    req.on('end',()=>resolve(data)); req.on('error',reject);
  });
}
const server = http.createServer(async (req,res)=>{
  if (!ALLOWED_IPS.has(clientIp(req))) return send(res,403,JSON.stringify({error:'Acesso não autorizado para este dispositivo.'}));
  const url = new URL(req.url, 'http://localhost');
  if (req.method === 'GET' && (url.pathname === '/browser-plugin/' || url.pathname === '/browser-plugin')) {
    try { return send(res,200,fs.readFileSync(PAGE,'utf8'),'text/html; charset=utf-8'); }
    catch (_) { return send(res,500,JSON.stringify({error:'Interface do plugin não encontrada.'})); }
  }
  if (!url.pathname.startsWith(PREFIX + '/')) return send(res,404,JSON.stringify({error:'Not found'}));
  const apiPath = url.pathname.slice(PREFIX.length);
  if (!allowedRoutes.has(apiPath)) return send(res,404,JSON.stringify({error:'Rota não permitida'}));
  if (req.method !== 'GET' && req.method !== 'POST') return send(res,405,JSON.stringify({error:'Method not allowed'}));
  // Reject cross-site browser requests. Nginx must preserve the original Host.
  const origin = req.headers.origin;
  const host = req.headers.host;
  if (origin) {
    try { if (new URL(origin).host !== host) return send(res,403,JSON.stringify({error:'Origem inválida'})); }
    catch (_) { return send(res,403,JSON.stringify({error:'Origem inválida'})); }
  }
  try {
    const body = req.method === 'POST' ? await readBody(req) : undefined;
    const upstream = await fetch(API_ORIGIN + apiPath, {
      method:req.method,
      headers:{'Accept':'application/json','Authorization':'Bearer '+API_TOKEN,...(body?{'Content-Type':'application/json'}:{})},
      body
    });
    const text = await upstream.text();
    return send(res,upstream.status,text,upstream.headers.get('content-type') || 'application/json; charset=utf-8');
  } catch (err) {
    return send(res,502,JSON.stringify({error:'Falha ao alcançar o Chromium/API local: '+err.message}));
  }
});
server.listen(PORT,HOST,()=>process.stdout.write('InfoAND Remote Plugin gateway listening on '+HOST+':'+PORT+'\n'));
