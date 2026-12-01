// Lyra 0.24.2: arrastrar la barra de progreso te deja donde sueltas. Antes cada paso del arrastre lanzaba su salto sin esperar al
// anterior y ganaba el que acababa el último: soltabas en el 10 % y te quedabas en el 53 %.
// Uso: python3 crear_epub.py && node barra.js
const { chromium } = require('playwright'); const http = require('http'), fs = require('fs'), path = require('path')
const root = process.env.ROOT || path.join(__dirname, '../../../marfil/src/main/assets'), port = process.env.PORT || 8771
const srv = http.createServer((q, r) => {
    let p = decodeURIComponent(q.url.split('?')[0]); const f = p.startsWith('/libro/') ? '/tmp/lt/t.epub' : path.join(root, p)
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
        const st = { title: 'Libro de prueba', file: 't.epub', location: null, fraction: 0, goto: null, settings: { flow: 'paginated', theme: 'light' }, notes: [], marks: [], stats: null, fondo: null, accent: null, name: 't.epub' }
        window.__guardado = []
        const base = { state: () => JSON.stringify(st), notes: () => '[]', saveProgress: (cfi, f) => window.__guardado.push(f) }
        window.Atrio = new Proxy(base, { get: (t, k) => k in t ? t[k] : (() => undefined) })
    })
    const errs = []; pg.on('pageerror', e => errs.push(String(e).slice(0, 200)))
    await pg.goto('http://localhost:' + port + '/lector/index.html'); await pg.waitForFunction(() => window.__view && window.__docs && window.__docs.length, null, { timeout: 25000 }).catch(() => { })
    await pg.waitForTimeout(2500)
    const arrastra = async vals => {
        await pg.evaluate(vs => { const r = document.querySelector('#p-barra'); r.dispatchEvent(new Event('pointerdown')); for (const v of vs) { r.value = String(v); r.dispatchEvent(new Event('input')) } r.dispatchEvent(new Event('change')) }, vals)
        await pg.waitForTimeout(2500)
        return pg.evaluate(() => ({ f: window.__view.lastLocation?.fraction, g: window.__guardado.at(-1), vivos: window.__docs.length }))
    }
    for (const [vals, quiero] of [[[0.9, 0.5, 0.1], 0.1], [[0.05, 0.35, 0.36, 0.7, 0.71, 0.4], 0.4], [[0.2, 0.95], 0.95]]) {
        const r = await arrastra(vals)
        ok(Math.abs(r.f - quiero) < 0.06, `soltando en el ${quiero * 100} % queda en el ${(r.f * 100).toFixed(1)} % (pasos ${vals.join(' → ')})`)
        ok(Math.abs(r.g - r.f) < 0.02, `y lo guardado es lo que se ve (${(r.g * 100).toFixed(1)} %)`)
    }
    const r = await pg.evaluate(() => window.__docs.every(d => d.doc.defaultView))
    ok(r, 'los capítulos que ya no están cargados no se quedan en memoria')
    ok(errs.length === 0, 'sin errores: ' + JSON.stringify(errs.slice(0, 2)))
    console.log(fallos ? `${fallos} fallos` : 'todo bien')
    await b.close(); srv.close(); process.exit(fallos ? 1 : 0)
})().catch(e => { console.log('ERR', e.message); process.exit(1) })
