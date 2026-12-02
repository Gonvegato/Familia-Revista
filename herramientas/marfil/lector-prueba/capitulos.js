// Lyra 0.25.1: al cambiar de capítulo no hay ningún fotograma vacío. Antes la página vieja se quitaba al empezar a cargar la nueva y, hasta
// que esta estaba maquetada, se veía el fondo (un parpadeo; más largo cuanto más grande el capítulo: los de un PDF adaptado como texto).
// Se hace con el procesador frenado (como un móvil lento) y fotos seguidas mientras se cambia de capítulo: todas tienen que tener texto.
// Uso: python3 crear_epub.py && node capitulos.js      (FOTOS=<carpeta> deja la foto más vacía de cada cambio)
const { chromium } = require('playwright'); const http = require('http'), fs = require('fs'), path = require('path')
const root = process.env.ROOT || path.join(__dirname, '../../../marfil/src/main/assets'), port = process.env.PORT || 8776
const srv = http.createServer((q, r) => {
    let p = decodeURIComponent(q.url.split('?')[0]); const f = p.startsWith('/libro/') ? '/tmp/lt/' + path.basename(p) : path.join(root, p)
    fs.readFile(f, (e, d) => {
        if (e) { r.writeHead(404); r.end(); return }
        const t = f.endsWith('.js') || f.endsWith('.mjs') ? 'text/javascript' : f.endsWith('.html') ? 'text/html' : f.endsWith('.css') ? 'text/css' : f.endsWith('.json') ? 'application/json' : 'application/octet-stream'
        r.writeHead(200, { 'Content-Type': t }); r.end(d)
    })
}).listen(port)
let fallos = 0
const ok = (c, t) => { console.log((c ? 'BIEN ' : 'MAL  ') + t); if (!c) fallos++ }
;(async () => {
    const b = await chromium.launch()
    // (LIBRO=t.pdf prueba un PDF adaptado como texto: python3 crear_pdf.py)
    const libro = process.env.LIBRO || 't.epub'
    for (const tema of ['light', 'negro']) for (const flujo of ['paginated', 'scrolled']) {
        const ctx = await b.newContext({ viewport: { width: 400, height: 760 }, hasTouch: true, isMobile: true }); const pg = await ctx.newPage()
        await pg.addInitScript(a => {
            const st = { title: 'Libro de prueba', file: a.libro, location: null, fraction: 0, goto: null, settings: { flow: a.flujo, theme: a.tema }, notes: [], marks: [], stats: null, fondo: null, accent: null, name: a.libro }
            window.Atrio = new Proxy({ state: () => JSON.stringify(st), notes: () => '[]' }, { get: (t, k) => k in t ? t[k] : (() => undefined) })
        }, { tema, flujo, libro })
        const errs = []; pg.on('pageerror', e => errs.push(String(e).slice(0, 200)))
        await pg.goto('http://localhost:' + port + '/lector/index.html'); await pg.waitForFunction(() => window.__view && window.__docs && window.__docs.length, null, { timeout: 25000 }).catch(() => { })
        await pg.waitForTimeout(1500); await pg.waitForFunction(() => !document.body.classList.contains('menu'), null, { timeout: 5000 }).catch(() => { }); await pg.waitForTimeout(300)
        // Cuánta «tinta» hay en una foto (píxeles que no son del color del fondo, en la zona de lectura), medido en una página aparte
        const mide = await ctx.newPage()
        const tinta = png => mide.evaluate(async b64 => {
            const img = await createImageBitmap(await (await fetch('data:image/png;base64,' + b64)).blob())
            const c = new OffscreenCanvas(img.width, img.height); const g = c.getContext('2d'); g.drawImage(img, 0, 0)
            const x0 = Math.round(img.width * 0.1), y0 = Math.round(img.height * 0.12), w = Math.round(img.width * 0.8), h = Math.round(img.height * 0.7)
            const d = g.getImageData(x0, y0, w, h).data
            // (el fondo es el color que más se repite; tinta, lo que se aparta claramente de él)
            const veces = new Map(); let f = 0, max = 0
            for (let i = 0; i < d.length; i += 16) { const k = (d[i] >> 3 << 10) | (d[i + 1] >> 3 << 5) | (d[i + 2] >> 3); const v = (veces.get(k) || 0) + 1; veces.set(k, v); if (v > max) { max = v; f = i } }
            const fr = d[f], fg = d[f + 1], fb = d[f + 2]; let n = 0
            for (let i = 0; i < d.length; i += 4) if (Math.abs(d[i] - fr) + Math.abs(d[i + 1] - fg) + Math.abs(d[i + 2] - fb) > 90) n++
            return n / (w * h)
        }, png)
        const cdp = await ctx.newCDPSession(pg)
        await cdp.send('Emulation.setCPUThrottlingRate', { rate: 8 })
        const caps = await pg.evaluate(() => window.__view.book.sections.length)
        if (libro.endsWith('.pdf')) ok(await pg.evaluate(() => !!window.__view.book.reflow) && caps >= 4, `${tema} · ${flujo}: es un PDF adaptado como texto, con ${caps} capítulos`)
        const base = await tinta((await pg.screenshot()).toString('base64'))
        // Todos los fotogramas que el navegador llega a pintar mientras se cambia de capítulo (no fotos sueltas: el vacío puede durar un
        // solo fotograma), y después se mira cuánta tinta tiene cada uno
        const cuadros = []
        cdp.on('Page.screencastFrame', f => { cuadros.push(f.data); cdp.send('Page.screencastFrameAck', { sessionId: f.sessionId }).catch(() => { }) })
        await cdp.send('Page.startScreencast', { format: 'png', everyNthFrame: 1 })
        for (const destino of [1, 2, 3, 1, 0, 2, 4, 5, 3].filter(i => i < caps))
            await pg.evaluate(i => window.__view.goTo(i).then(() => new Promise(r => setTimeout(r, 350))), destino)
        await cdp.send('Page.stopScreencast'); await pg.waitForTimeout(200)
        let peor = 1, fotos = 0, vacias = 0, peorFoto = null
        for (const c of cuadros) {
            const t = await tinta(c); fotos++
            if (t < peor) { peor = t; peorFoto = Buffer.from(c, 'base64') }
            if (t < base * 0.15) vacias++
        }
        await cdp.send('Emulation.setCPUThrottlingRate', { rate: 1 })
        if (process.env.FOTOS && peorFoto) fs.writeFileSync(path.join(process.env.FOTOS, `capitulos_${tema}_${flujo}_peor.png`), peorFoto)
        ok(fotos >= 4, `${tema} · ${flujo}: ${fotos} fotogramas pintados mientras se cambiaba de capítulo (una página normal tiene ${(base * 100).toFixed(1)} % de tinta)`)
        ok(vacias === 0, `${tema} · ${flujo}: ninguna vacía (la que menos, ${(peor * 100).toFixed(1)} %; vacías: ${vacias})`)
        const fin = await pg.evaluate(() => ({ i: window.__view.lastLocation?.section?.current ?? window.__view.lastLocation?.index, vivos: window.__docs.length }))
        ok(errs.length === 0, `${tema} · ${flujo}: sin errores ` + JSON.stringify(errs.slice(0, 2)))
        await ctx.close()
    }
    console.log(fallos ? `${fallos} fallos` : 'todo bien')
    await b.close(); srv.close(); process.exit(fallos ? 1 : 0)
})()
