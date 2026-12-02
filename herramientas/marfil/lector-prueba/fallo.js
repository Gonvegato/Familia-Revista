// Lyra 0.24.1: si el libro no se puede abrir (el archivo ya no está), la pantalla del fallo tiene por dónde salir. Antes quedaba el
// texto del error y nada que tocar.
// Uso: node fallo.js   (no hace falta el EPUB de prueba: aquí el libro no existe a propósito)
const { chromium } = require('playwright'); const http = require('http'), fs = require('fs'), path = require('path')
const root = process.env.ROOT || path.join(__dirname, '../../../marfil/src/main/assets'), port = process.env.PORT || 8773
const srv = http.createServer((q, r) => {
    const p = decodeURIComponent(q.url.split('?')[0])
    if (p.startsWith('/libro/')) { r.writeHead(404); r.end(); return }
    const f = path.join(root, p)
    fs.readFile(f, (e, d) => {
        if (e) { r.writeHead(404); r.end(); return }
        const t = f.endsWith('.js') || f.endsWith('.mjs') ? 'text/javascript' : f.endsWith('.html') ? 'text/html' : f.endsWith('.css') ? 'text/css' : f.endsWith('.json') ? 'application/json' : 'application/octet-stream'
        r.writeHead(200, { 'Content-Type': t }); r.end(d)
    })
}).listen(port)
let fallos = 0
const ok = (c, t) => { console.log((c ? 'BIEN ' : 'MAL  ') + t); if (!c) fallos++ }
;(async () => {
    const b = await chromium.launch(); const ctx = await b.newContext({ viewport: { width: 400, height: 760 }, hasTouch: true, isMobile: true }); const pg = await ctx.newPage()
    await pg.addInitScript(() => {
        const st = { title: 'Libro que no está', file: 'no-esta.epub', location: null, fraction: 0, goto: null, settings: { flow: 'paginated', theme: 'light' }, notes: [], marks: [], stats: null, fondo: null }
        window.__cerrado = 0
        const base = { state: () => JSON.stringify(st), notes: () => '[]', close: () => { window.__cerrado++ } }
        window.Atrio = new Proxy(base, { get: (t, k) => k in t ? t[k] : (() => undefined) })
    })
    await pg.goto('http://localhost:' + port + '/lector/index.html')
    await pg.waitForSelector('#carga-volver', { timeout: 30000 }).catch(() => { })
    const v = await pg.evaluate(() => { const b = document.querySelector('#carga-volver'); if (!b) return null; const r = b.getBoundingClientRect(); return { texto: b.textContent, alto: r.height, ancho: r.width, visible: getComputedStyle(b).visibility !== 'hidden' && r.width > 0, error: document.querySelector('#carga-txt').textContent } })
    ok(!!v, 'el fallo al abrir tiene un botón para salir')
    if (v) {
        ok(v.visible && v.alto >= 36, `se ve y se puede tocar (${Math.round(v.ancho)}×${Math.round(v.alto)} px): «${v.texto}»`)
        ok(v.error && v.error !== 'Abriendo el libro…', 'y sigue diciendo qué ha fallado: ' + v.error.slice(0, 80))
        await pg.tap('#carga-volver')
        ok(await pg.evaluate(() => window.__cerrado) === 1, 'tocarlo cierra el lector')
    }
    console.log(fallos ? `${fallos} fallos` : 'todo bien')
    await b.close(); srv.close(); process.exit(fallos ? 1 : 0)
})()
