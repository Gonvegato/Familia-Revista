// Lyra 0.25.0: la pregunta de un salto largo («Voy por aquí») se queda en pantalla mientras sigas en el salto (antes: un aviso de 12 s), y al
// abrir un libro que cerraste en mitad de un salto se ofrece ir a donde lo dejaste.
// Uso: python3 crear_epub.py && node salto.js      (FOTOS=<carpeta> deja capturas)
const { chromium } = require('playwright'); const http = require('http'), fs = require('fs'), path = require('path')
const root = process.env.ROOT || path.join(__dirname, '../../../marfil/src/main/assets'), port = process.env.PORT || 8775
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
const abre = async (b, ancho, estado) => {
    const ctx = await b.newContext({ viewport: { width: ancho, height: 740 }, hasTouch: true, isMobile: true }); const pg = await ctx.newPage()
    await pg.addInitScript(extra => {
        const st = Object.assign({ title: 'Libro de prueba', file: 't.epub', location: null, fraction: 0, goto: null, settings: { flow: 'paginated', theme: 'light' }, notes: [], marks: [], stats: null, fondo: null, accent: null, name: 't.epub' }, extra)
        window.__fijado = []
        const base = { state: () => JSON.stringify(st), notes: () => '[]', fijarPosicion: (cfi, f) => window.__fijado.push(f) }
        window.Atrio = new Proxy(base, { get: (t, k) => k in t ? t[k] : (() => undefined) })
    }, estado || {})
    const errs = []; pg.on('pageerror', e => errs.push(String(e).slice(0, 200)))
    await pg.goto('http://localhost:' + port + '/lector/index.html'); await pg.waitForFunction(() => window.__view && window.__docs && window.__docs.length, null, { timeout: 25000 }).catch(() => { })
    await pg.waitForTimeout(1500); await pg.waitForFunction(() => !document.body.classList.contains('menu'), null, { timeout: 5000 }).catch(() => { }); await pg.waitForTimeout(300)
    return { ctx, pg, errs }
}
const caja = (pg, sel) => pg.evaluate(s => { const e = document.querySelector(s); if (!e || e.classList.contains('oculta')) return null; const c = e.getBoundingClientRect(); return { txt: e.textContent, izq: Math.round(c.left), der: Math.round(innerWidth - c.right), abajo: Math.round(innerHeight - c.bottom), alto: Math.round(c.height) } }, sel)
;(async () => {
    const b = await chromium.launch()
    for (const ancho of [360, 800]) {
        console.log(`— pantalla de ${ancho} px de ancho`)
        const { ctx, pg, errs } = await abre(b, ancho)
        // La app dice que hay un salto (lo decide el móvil): la pregunta sale y SE QUEDA
        await pg.evaluate(() => window.atrioSalto(99, 1)); await pg.waitForTimeout(300)
        let s = await caja(pg, '#salto')
        ok(!!s && s.txt.includes('99 %') && s.txt.includes('1 %') && /Voy por aquí/i.test(s.txt), 'la pregunta sale: ' + (s && s.txt))
        ok(!!s && s.izq >= 16 && s.der >= 16, `con margen a los lados de la pantalla (${s && s.izq} y ${s && s.der} px)`)
        const dentro = await pg.evaluate(() => { const b = document.querySelector('#salto'), sp = b.querySelector('span'), bt = b.querySelector('button'); const c = b.getBoundingClientRect(), a = sp.getBoundingClientRect(), z = bt.getBoundingClientRect(); const r = document.createRange(); r.selectNodeContents(bt); const t = r.getBoundingClientRect()
            return { textoIzq: Math.round(a.left - c.left), entre: Math.round(z.left - a.right), botonDer: Math.round(c.right - z.right), enBoton: Math.round(Math.min(t.left - z.left, z.right - t.right)) } })
        ok(dentro.textoIzq >= 10 && dentro.entre >= 10 && dentro.botonDer >= 6 && dentro.enBoton >= 8, `y por dentro: texto a ${dentro.textoIzq} px del borde, ${dentro.entre} px hasta el botón, el botón a ${dentro.botonDer} px del borde y su letra a ${dentro.enBoton} px del suyo`)
        if (process.env.FOTOS) await pg.screenshot({ path: path.join(process.env.FOTOS, `salto_${ancho}.png`) })
        await pg.waitForTimeout(13500)
        ok(!!(await caja(pg, '#salto')), 'a los 13 segundos sigue ahí (antes se iba a los 12)')
        // Sigues leyendo dentro del salto: se pone al día con el sitio por el que vas
        await pg.evaluate(() => window.atrioSalto(99, 3)); await pg.waitForTimeout(100)
        s = await caja(pg, '#salto'); ok(s && s.txt.includes('3 %'), 'se pone al día mientras lees: ' + (s && s.txt))
        // «Voy por aquí»: se fija la posición y la pregunta se quita
        await pg.tap('#salto button'); await pg.waitForTimeout(300)
        ok((await pg.evaluate(() => window.__fijado.length)) === 1 && !(await caja(pg, '#salto')), '«Voy por aquí» fija la posición y quita la pregunta')
        // Volver cerca de donde estabas (lo dice el móvil): se quita sola
        await pg.evaluate(() => window.atrioSalto(50, 2)); await pg.waitForTimeout(100)
        await pg.evaluate(() => window.atrioSaltoFin()); await pg.waitForTimeout(100)
        ok(!(await caja(pg, '#salto')), 'al volver cerca de donde estabas se quita sola')
        ok(errs.length === 0, 'sin errores: ' + JSON.stringify(errs.slice(0, 2)))
        await ctx.close()
    }
    // Al abrir un libro que se cerró en mitad de un salto: «Lo dejaste en el 12 % · Ir allí»
    {
        const primero = await abre(b, 360)
        const cfi = await primero.pg.evaluate(async () => { await window.__view.goToFraction(0.5); await new Promise(r => setTimeout(r, 800)); return window.__view.lastLocation?.cfi })
        await primero.ctx.close()
        const { ctx, pg, errs } = await abre(b, 360, { dejado: { cfi, fraction: 0.5 } })
        await pg.waitForTimeout(1200)
        const v = await caja(pg, '#volver')
        ok(!!v && /Lo dejaste en el 50\s?% · Ir allí/.test(v.txt), 'al abrir se ofrece ir a donde lo dejaste: ' + (v && v.txt))
        ok(!!v && v.izq >= 16 && v.der >= 16, `con margen a los lados (${v && v.izq} y ${v && v.der} px)`)
        if (process.env.FOTOS) await pg.screenshot({ path: path.join(process.env.FOTOS, 'salto_dejado.png') })
        await pg.tap('#volver'); await pg.waitForTimeout(1200)
        const f = await pg.evaluate(() => window.__view.lastLocation?.fraction)
        ok(Math.abs(f - 0.5) < 0.08, 'y tocarlo lleva allí (' + Math.round(f * 100) + ' %)')
        ok(errs.length === 0, 'sin errores: ' + JSON.stringify(errs.slice(0, 2)))
        await ctx.close()
    }
    console.log(fallos ? `${fallos} fallos` : 'todo bien')
    await b.close(); srv.close(); process.exit(fallos ? 1 : 0)
})()
