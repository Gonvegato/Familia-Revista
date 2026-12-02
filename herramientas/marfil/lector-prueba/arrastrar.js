// Lyra 0.25.0: subrayar manteniendo pulsada una palabra y arrastrando hasta otra. Al soltar, el tramo queda subrayado y sale su barra
// (nota, copiar, buscar, compartir, quitar). Mantener sin mover sigue enseñando la palabra (su significado).
// Uso: python3 crear_epub.py && node arrastrar.js      (FOTOS=<carpeta> deja capturas)
const { chromium } = require('playwright'); const http = require('http'), fs = require('fs'), path = require('path')
const root = process.env.ROOT || path.join(__dirname, '../../../marfil/src/main/assets'), port = process.env.PORT || 8774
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
    const b = await chromium.launch()
    for (const [ancho, alto] of [[360, 740], [800, 1100]]) {
        console.log(`— pantalla de ${ancho}×${alto}`)
        const ctx = await b.newContext({ viewport: { width: ancho, height: alto }, hasTouch: true, isMobile: true }); const pg = await ctx.newPage()
        await pg.addInitScript(() => {
            const st = { title: 'Libro de prueba', file: 't.epub', location: null, fraction: 0, goto: null, settings: { flow: 'paginated', theme: 'light' }, notes: [], marks: [], stats: null, fondo: null, accent: null, name: 't.epub' }
            window.__notas = []; window.__vibra = 0
            const base = { state: () => JSON.stringify(st), notes: () => '[]', saveAnnotations: j => window.__notas.push(JSON.parse(j)), buzz: () => { window.__vibra++ },
                lookup: (w, s, id) => setTimeout(() => window.atrioResult(id, { lang: 'es', defs: ['Definición de prueba de «' + w + '».'] }), 50) }
            window.Atrio = new Proxy(base, { get: (t, k) => k in t ? t[k] : (() => undefined) })
        })
        const errs = []; pg.on('pageerror', e => errs.push(String(e).slice(0, 200)))
        await pg.goto('http://localhost:' + port + '/lector/index.html'); await pg.waitForFunction(() => window.__view && window.__docs && window.__docs.length, null, { timeout: 25000 }).catch(() => { })
        await pg.waitForTimeout(1500); await pg.waitForFunction(() => !document.body.classList.contains('menu'), null, { timeout: 5000 }).catch(() => { }); await pg.waitForTimeout(300)
        const cdp = await ctx.newCDPSession(pg)
        const T = (type, x, y) => cdp.send('Input.dispatchTouchEvent', { type, touchPoints: type === 'touchEnd' ? [] : [{ x, y }] })
        // Dos palabras que se ven en la página: la 3.ª y la 14.ª del primer párrafo largo que esté en pantalla (en coordenadas de la pantalla)
        const pts = await pg.evaluate(() => {
            for (const { doc } of window.__docs) {
                const fr = doc.defaultView.frameElement.getBoundingClientRect()
                for (const p of doc.querySelectorAll('p')) {
                    const n = [...p.childNodes].find(x => x.nodeType === 3 && x.data.trim().split(/\s+/).length > 20); if (!n) continue
                    const palabras = [...n.data.matchAll(/\S+/g)]
                    const caja = i => { const r = doc.createRange(); r.setStart(n, palabras[i].index); r.setEnd(n, palabras[i].index + palabras[i][0].length); const c = r.getBoundingClientRect(); return { x: fr.left + c.left + c.width / 2, y: fr.top + c.top + c.height / 2, t: palabras[i][0] } }
                    const a = caja(2), z = caja(13)
                    if (a.x > 0 && a.x < innerWidth && z.x > 0 && z.x < innerWidth && a.y > 0 && z.y < innerHeight) return { a, z, entre: palabras.slice(2, 14).map(m => m[0]).join(' ') }
                }
            }
            return null
        })
        ok(!!pts, 'hay dos palabras a la vista para arrastrar entre ellas')
        if (!pts) { await ctx.close(); continue }
        const limpio = s => s.replace(/[.,;:!?«»"“”()—-]+$/g, '').replace(/^[«"“(—-]+/g, '')
        // 1) Mantener sin mover: la palabra, como siempre (y nada subrayado)
        await T('touchStart', pts.a.x, pts.a.y); await pg.waitForTimeout(650); await T('touchEnd'); await pg.waitForTimeout(350)
        const sola = await pg.evaluate(() => ({ pal: !document.querySelector('#palabra').classList.contains('oculta'), w: document.querySelector('#pal-w').textContent, notas: window.__notas.length, sel: !document.querySelector('#sel').classList.contains('oculta') }))
        ok(sola.pal && limpio(sola.w) === limpio(pts.a.t), `mantener sin mover enseña la palabra («${sola.w}»)`)
        ok(sola.notas === 0 && !sola.sel, 'y no subraya nada')
        await pg.evaluate(() => document.querySelector('#p-copiar').click()); await pg.waitForTimeout(200)
        // 2) Mantener y arrastrar hasta otra palabra: el tramo se marca según se mueve el dedo y queda subrayado al soltar
        const antes = await pg.evaluate(() => window.__view?.lastLocation?.fraction ?? null)
        await T('touchStart', pts.a.x, pts.a.y); await pg.waitForTimeout(650)
        const pasos = 14
        for (let i = 1; i <= pasos; i++) { await T('touchMove', pts.a.x + (pts.z.x - pts.a.x) * i / pasos, pts.a.y + (pts.z.y - pts.a.y) * i / pasos); await pg.waitForTimeout(20) }
        const durante = await pg.evaluate(() => ({ pal: !document.querySelector('#palabra').classList.contains('oculta'), notas: window.__notas.length }))
        ok(!durante.pal, 'al arrastrar, la tarjeta de la palabra se quita')
        ok(durante.notas === 0, 'y hasta soltar no se guarda nada')
        if (process.env.FOTOS) await pg.screenshot({ path: path.join(process.env.FOTOS, `arrastrar_${ancho}_durante.png`) })
        await T('touchEnd'); await pg.waitForTimeout(500)
        const tras = await pg.evaluate(() => ({ notas: window.__notas.at(-1) || [], sel: !document.querySelector('#sel').classList.contains('oculta'), cita: document.querySelector('#s-cita').textContent, pend: !document.querySelector('#pend').classList.contains('oculta'), f: window.__view?.lastLocation?.fraction ?? null }))
        const texto = (tras.notas.at(-1)?.text || '')
        ok(tras.notas.length === 1, 'al soltar hay un subrayado guardado')
        ok(limpio(texto.split(' ')[0]) === limpio(pts.a.t) && limpio(texto.split(' ').at(-1)) === limpio(pts.z.t), `va de «${pts.a.t}» a «${pts.z.t}»: «${texto.slice(0, 70)}…»`)
        ok(tras.sel && !tras.pend, 'y sale su barra de acciones (sin el paso de «mantén pulsada la última palabra»)')
        ok(tras.f === antes, 'la página no se ha movido mientras tanto')
        // Los botones de la barra: ningún texto pegado al borde de su casilla ni cortado
        const botones = await pg.evaluate(() => [...document.querySelectorAll('#sel .acc button')].filter(b => getComputedStyle(b).display !== 'none').map(b => {
            const c = b.getBoundingClientRect(); const r = document.createRange(); r.selectNodeContents(b); const t = r.getBoundingClientRect()
            // (hasta la raya que separa las casillas: el filete de la derecha es de la propia casilla)
            return { txt: b.textContent, izq: Math.round(t.left - c.left), der: Math.round(c.right - t.right - parseFloat(getComputedStyle(b).borderRightWidth)), corta: b.scrollWidth > b.clientWidth + 1, alto: Math.round(c.height) }
        }))
        for (const x of botones) ok(x.izq >= 6 && x.der >= 6 && !x.corta, `«${x.txt}»: ${x.izq} px a la izquierda y ${x.der} px a la derecha de su casilla (alto ${x.alto})`)
        if (process.env.FOTOS) await pg.screenshot({ path: path.join(process.env.FOTOS, `arrastrar_${ancho}_barra.png`) })
        // 3) Hacia atrás (de la última a la primera) da el mismo tramo
        await pg.evaluate(() => { document.querySelector('#s-borrar').click() }); await pg.waitForTimeout(300)
        await T('touchStart', pts.z.x, pts.z.y); await pg.waitForTimeout(650)
        for (let i = 1; i <= pasos; i++) { await T('touchMove', pts.z.x + (pts.a.x - pts.z.x) * i / pasos, pts.z.y + (pts.a.y - pts.z.y) * i / pasos); await pg.waitForTimeout(20) }
        await T('touchEnd'); await pg.waitForTimeout(500)
        const atras = await pg.evaluate(() => (window.__notas.at(-1) || []).at(-1)?.text || '')
        ok(atras === texto, 'arrastrando hacia atrás queda el mismo tramo')
        ok(errs.length === 0, 'sin errores: ' + JSON.stringify(errs.slice(0, 2)))
        await ctx.close()
    }
    console.log(fallos ? `${fallos} fallos` : 'todo bien')
    await b.close(); srv.close(); process.exit(fallos ? 1 : 0)
})()
