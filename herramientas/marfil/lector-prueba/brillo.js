// Lyra 0.24.1: el brillo del lector. Deslizar por el borde izquierdo lo cambia poco a poco desde el que hay (sin saltos), la
// página no se mueve, al soltar se queda puesto (no vuelve al del móvil) y se guarda; con «Solo en el lector» no se toca el
// brillo del móvil. En Letra y página → Brillo, la barra hace lo mismo y «El del móvil» lo devuelve.
// Uso: python3 crear_epub.py && ROOT=<marfil/src/main/assets> FLOW=paginated node brillo.js
const { chromium } = require('playwright'); const http = require('http'), fs = require('fs'), path = require('path')
const root = process.env.ROOT || path.join(__dirname, '../../../marfil/src/main/assets'), port = process.env.PORT || 8768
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
        window.__brillo = []; window.__movil = []; window.__guardado = []
        const base = {
            state: () => JSON.stringify(st), brilloActual: () => 0.4, notes: () => '[]',
            setBrightness: v => window.__brillo.push(v), brilloMovil: v => { window.__movil.push(v); return 'ok' },
            saveSettings: j => window.__guardado.push(JSON.parse(j)),
        }
        window.Atrio = new Proxy(base, { get: (t, k) => k in t ? t[k] : (() => undefined) })
    })
    const errs = []; pg.on('pageerror', e => errs.push(String(e).slice(0, 200)))
    await pg.goto('http://localhost:' + port + '/lector/index.html'); await pg.waitForFunction(() => window.__view && window.__docs && window.__docs.length, null, { timeout: 25000 }).catch(() => { })
    await pg.waitForTimeout(1500); await pg.waitForFunction(() => !document.body.classList.contains("menu"), null, { timeout: 5000 }).catch(() => { }); await pg.waitForTimeout(300)
    ok(errs.length === 0, 'sin errores al abrir: ' + JSON.stringify(errs.slice(0, 2)))
    const cdp = await ctx.newCDPSession(pg)
    const T = (type, x, y) => cdp.send('Input.dispatchTouchEvent', { type, touchPoints: type === 'touchEnd' ? [] : [{ x, y }] })
    const pos = () => pg.evaluate(() => window.__view?.lastLocation?.fraction ?? window.__view?.renderer?.start ?? null)
    const antes = await pos()
    await pg.evaluate(() => { window.__brillo.length = 0 })
    // Deslizar hacia arriba por el borde izquierdo (x = 20), de 500 a 272 en pasos de 12 px
    await T('touchStart', 20, 500)
    for (let y = 488; y >= 272; y -= 12) { await T('touchMove', 20, y); await pg.waitForTimeout(16) }
    const durante = await pg.evaluate(() => ({ b: [...window.__brillo], ind: document.querySelector('#brillo-ind')?.classList.contains('on'), txt: document.querySelector('#brillo-ind .bi-txt')?.textContent }))
    if (process.env.FOTOS) await pg.screenshot({ path: path.join(process.env.FOTOS, 'brillo_deslizar.png') })
    await T('touchEnd'); await pg.waitForTimeout(300)
    const tras = await pg.evaluate(() => ({ b: [...window.__brillo], movil: [...window.__movil], g: window.__guardado.at(-1) }))
    const vals = durante.b
    ok(vals.length > 5, 'el brillo cambia mientras se desliza (' + vals.length + ' cambios)')
    ok(vals.length > 0 && Math.abs(vals[0] - 0.4) <= 0.06, 'empieza cerca del que había (0,4): ' + vals[0])
    ok(vals.every((v, i) => i === 0 || v >= vals[i - 1]), 'sube sin saltos hacia atrás')
    ok(vals.every((v, i) => i === 0 || v - vals[i - 1] <= 0.05), 'sin saltos grandes entre un paso y otro')
    const fin = vals.at(-1)
    ok(Math.abs(fin - (0.4 + (500 - 272 - 14) / (760 * 0.6))) < 0.06, 'deslizar 228 px ≈ medio recorrido (' + fin + ')')
    ok(durante.ind === true, 'se ve la barra del brillo a la izquierda (' + durante.txt + ')')
    ok(!tras.b.slice(vals.length).some(v => v < 0), 'al soltar no vuelve al del móvil (no hay salto)')
    ok(tras.g && Math.abs(tras.g.brightness - fin) < 0.001, 'al soltar se guarda el brillo del lector (' + (tras.g && tras.g.brightness) + ')')
    ok(tras.movil.length === 0, 'con «Solo en el lector» no se toca el brillo del móvil')
    ok((await pos()) === antes, 'la página no se ha movido')
    // Las opciones: Letra y página → Brillo
    await pg.click('#b-ajustes').catch(() => { })
    await pg.evaluate(() => document.querySelector('#b-ajustes')?.click())
    await pg.waitForTimeout(400)
    const hay = await pg.evaluate(() => !!document.querySelector('#brillo'))
    ok(hay, 'en Letra y página hay una barra de brillo')
    if (hay) {
        await pg.evaluate(() => { const r = document.querySelector('#brillo'); r.value = '25'; r.dispatchEvent(new Event('input')); r.dispatchEvent(new Event('change')) })
        await pg.waitForTimeout(200)
        const r1 = await pg.evaluate(() => ({ ult: window.__brillo.at(-1), g: window.__guardado.at(-1).brightness, val: document.querySelector('#brillo-val')?.textContent }))
        ok(r1.ult === 0.25 && r1.g === 0.25, 'la barra pone y guarda el 25 % (' + JSON.stringify(r1) + ')')
        // «También en el móvil»: al moverla, también va al móvil
        await pg.evaluate(() => [...document.querySelectorAll('.chip[data-k="brilloMovil"]')].find(b => b.dataset.v === 'true')?.click())
        await pg.waitForTimeout(200)
        await pg.evaluate(() => { const r = document.querySelector('#brillo'); r.value = '60'; r.dispatchEvent(new Event('input')); r.dispatchEvent(new Event('change')) })
        await pg.waitForTimeout(200)
        const r2 = await pg.evaluate(() => ({ movil: window.__movil.at(-1), ult: window.__brillo.at(-1) }))
        ok(r2.movil === 0.6 && r2.ult === 0.6, 'con «También en el móvil» va al móvil y el lector se queda igual (' + JSON.stringify(r2) + ')')
        // «El del móvil»: vuelve a -1
        await pg.evaluate(() => [...document.querySelectorAll('.chip[data-k="brilloComoMovil"]')].find(b => b.dataset.v === 'true')?.click())
        await pg.waitForTimeout(200)
        const r3 = await pg.evaluate(() => ({ ult: window.__brillo.at(-1), g: window.__guardado.at(-1).brightness }))
        ok(r3.ult === -1 && r3.g === -1, '«El del móvil» devuelve el brillo al del móvil (' + JSON.stringify(r3) + ')')
        if (process.env.FOTOS) await pg.screenshot({ path: path.join(process.env.FOTOS, 'brillo_panel.png') })
    }
    console.log(fallos ? `${fallos} fallos` : 'todo bien')
    await b.close(); srv.close(); process.exit(fallos ? 1 : 0)
})().catch(e => { console.log('ERR', e.message); process.exit(1) })
