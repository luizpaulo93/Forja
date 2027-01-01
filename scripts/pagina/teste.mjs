// SPDX-License-Identifier: GPL-3.0-or-later
// A página do controle por IP nos dois motores de navegador: o WebKit, que é o do iPhone, e o Chromium, o do Android. O jogo é a Bancada, dos testes do core.
// Uso: node teste.mjs <pasta das classes> <pasta das fotos>
import { webkit, chromium, devices } from "playwright";
import { spawn } from "node:child_process";
import { createInterface } from "node:readline";
import { mkdirSync } from "node:fs";
const [classes, fotos] = process.argv.slice(2); mkdirSync(fotos, { recursive: true });
const j = spawn("java", ["-cp", classes, "app.forja.core.celular.Bancada", fotos + "/../ip.p12"], { stdio: ["pipe", "pipe", "inherit"] });
const fila = [], linhas = []; createInterface({ input: j.stdout }).on("line", l => { const f = fila.shift(); f ? f(l) : linhas.push(l); });
const linha = () => linhas.length ? Promise.resolve(linhas.shift()) : new Promise(f => fila.push(f));
const ordem = async s => { j.stdin.write(s + "\n"); return linha(); }, estado = async () => JSON.parse(await ordem("estado"));
const espera = ms => new Promise(f => setTimeout(f, ms));
let falhas = 0; const certo = (o, bom) => { console.log((bom ? "ok    " : "FALHA ") + o); if (!bom) falhas++; };
if (await linha() !== "pronto") throw new Error("a bancada não ligou");
const A = 1, B = 2, CLIQUE2 = 1 << 21, perto = (a, b, f = .3) => a.every((x, i) => Math.abs(x - b[i]) <= f);

/** Sensores de mentira: o iPhone dá a força com o sinal trocado e pede licença num toque */
const sensores = apple => `(() => {
  window.__m = [0, 0, 9.80665, 0, 0, 0];
  const E = function DeviceMotionEvent() {}; if (${apple}) E.requestPermission = async () => { window.__pediu = (window.__pediu || 0) + 1; return "granted"; };
  Object.defineProperty(window, "DeviceMotionEvent", { value: E, configurable: true });
  if (location.protocol === "https:") setInterval(() => { const m = window.__m, s = ${apple} ? -1 : 1, g = 180 / Math.PI, e = new Event("devicemotion");
    Object.defineProperties(e, { accelerationIncludingGravity: { value: { x: s * m[0], y: s * m[1], z: s * m[2] } }, rotationRate: { value: { alpha: g * m[3], beta: g * m[4], gamma: g * m[5] } } }); window.dispatchEvent(e); }, 16);
})();`;

async function segura(p, pontos, ms = 350) {   // dedos de verdade para a página: eventos de toque no canvas, na tela como a pessoa a vê
  const manda = (tipo, l) => p.evaluate(([tipo, l]) => { const c = document.getElementById("tela"), t = l.map(([x, y], i) => ({ identifier: i, clientX: x, clientY: y, target: c })), e = new Event(tipo, { cancelable: true, bubbles: true });
    Object.defineProperties(e, { changedTouches: { value: t }, touches: { value: tipo === "touchend" ? [] : t }, targetTouches: { value: tipo === "touchend" ? [] : t } }); c.dispatchEvent(e); }, [tipo, l]);
  await manda("touchstart", pontos.map(q => q.slice(0, 2))); if (pontos.some(q => q.length > 2)) await manda("touchmove", pontos.map(q => q.length > 2 ? q.slice(2) : q));
  await espera(ms); const r = await estado(); await manda("touchend", pontos.map(q => q.length > 2 ? q.slice(2) : q)); await espera(200); return r;
}
/** Onde um botão está, na tela como a pessoa a vê */
const onde = (p, nome) => p.evaluate(n => { let c; for (const q of pecas) for (const u of q.um) if (u.n === n) c = [(u.r[0] + u.r[2]) / 2, (u.r[1] + u.r[3]) / 2]; if (n === "esq" || n === "dir") { const q = al[n === "esq" ? 0 : 1].q; c = [q.x, q.y]; }
  const a = c[0] + L.x, b = c[1] + L.y; return giro === 90 ? [innerWidth - b, a] : giro === -90 ? [b, innerHeight - a] : [a, b]; }, nome);
const botao = (p, t) => p.getByRole("button", { name: t, exact: true });

for (const [nome, motor, aparelho] of [["iphone", webkit, devices["iPhone 14"]], ["android", chromium, devices["Pixel 7"]]]) {
  const apple = nome === "iphone", n = await motor.launch();
  const novo = async extra => { const c = await n.newContext({ ...aparelho, ignoreHTTPSErrors: true }); await c.addInitScript(sensores(apple)); if (extra) await c.addInitScript(extra); const p = await c.newPage(); p.on("pageerror", e => certo(`${nome}: erro na página: ${e}`, false)); return p; };
  const foto = (p, f) => p.screenshot({ path: `${fotos}/${nome}-${f}.png` });
  try {
    // ---- só botões, sem aviso nenhum ----
    await ordem("reinicia 8"); let p = await novo(); await p.goto("http://127.0.0.1:47813/#k=abc123");
    await botao(p, "Entrar").waitFor({ timeout: 8000 }); await foto(p, "1-entrar"); await botao(p, "Entrar").tap(); await p.locator("#mesa").waitFor({ timeout: 8000 }); await espera(600); await foto(p, "2-completo");
    let e = await estado(); certo(`${nome}: quem leu o código entra sem pergunta: ${e.nome}`, e.ligado && e.nome === (apple ? "iPhone" : "Pixel 7"));
    e = await segura(p, [await onde(p, "A")]); certo(`${nome}: o A chega: ${e.b}`, e.b === A); e = await estado(); certo(`${nome}: e solta: ${e.b}`, e.b === 0);
    e = await segura(p, [await onde(p, "B"), await onde(p, "RS")]); certo(`${nome}: dois dedos: ${e.b}`, e.b === (B | CLIQUE2));
    // deitada num celular em pé, a direita de quem segura é para baixo na tela
    const d = await onde(p, "dir"); e = await segura(p, [[...d, d[0], d[1] + 60]]); certo(`${nome}: o direcional da direita vai para a direita: ${e.x2}, ${e.y2}, e o outro fica: ${e.x}`, e.x2 > .5 && Math.abs(e.y2) < .15 && e.x === 0);
    // arrumar um botão
    await p.locator("#ajuste").tap(); const a = await onde(p, "A"); await segura(p, [[...a, a[0] - 70, a[1] - 90]]); e = await estado(); certo(`${nome}: no ajuste o jogo não recebe nada: ${e.b}`, e.b === 0); await foto(p, "3-ajuste"); await p.locator("#ajuste").tap();
    const a2 = await onde(p, "A"); certo(`${nome}: o A mudou de lugar`, Math.hypot(a2[0] - a[0], a2[1] - a[1]) > 60); e = await segura(p, [a2]); certo(`${nome}: e funciona no lugar novo: ${e.b}`, e.b === A);
    for (const q of [4, 5, 6, 7, 9]) { await ordem("desenho " + q); await espera(900); await foto(p, "desenho-" + q); }
    await ordem("desenho 8"); await espera(900); certo(`${nome}: a arrumação ficou guardada`, perto(await onde(p, "A"), a2, 1.5));
    await p.close(); await espera(700); e = await estado(); certo(`${nome}: fechou a página, o jogo soltou o controle`, !e.ligado);

    // ---- com movimento: a página segura, a licença e a posição de entrada ----
    await ordem("desenho 0"); p = await novo(); p.on("requestfailed", r => console.log("      não carregou: " + r.url().split("#")[0] + " " + r.failure()?.errorText)); await p.goto("http://127.0.0.1:47813/#k=abc123"); await botao(p, "Continuar").waitFor(); await foto(p, "4-aviso"); await botao(p, "Continuar").tap(); await p.waitForURL(/^https:/);
    if (apple) { await botao(p, "Liberar o movimento").waitFor(); await foto(p, "5-liberar"); await botao(p, "Liberar o movimento").tap(); }
    await botao(p, "Entrar").waitFor(); await p.evaluate(() => { window.__m = [1.5, -8.9, 3.84, 0, 0, .5]; }); await espera(600); await foto(p, "6-posicao"); await botao(p, "Entrar").tap(); await p.locator("#mesa").waitFor(); await espera(900); await foto(p, "7-wii");
    e = await estado(); certo(`${nome}: no golfe, o jogo recebe o controle para baixo: ${e.m}`, e.ligado && perto(e.m.slice(0, 3), [0, -9.8, 0], .35)); certo(`${nome}: e o giro vem junto: ${e.m.slice(3)}`, Math.abs(Math.hypot(...e.m.slice(3)) - .5) < .08);
    certo(`${nome}: a conversa é por ${await p.evaluate(() => curto ? "pedidos curtos" : "WebSocket")}`, true);
    e = await segura(p, [await onde(p, "A")]); certo(`${nome}: o A do Wii chega: ${e.b}`, e.b === A);
    for (const q of [1, 3]) { await ordem("desenho " + q); await espera(900); await foto(p, "desenho-" + q); }
    // o celular virou e o navegador girou a página: os botões acompanham a mão
    const v = p.viewportSize(); await p.evaluate(() => document.fullscreenElement && document.exitFullscreen()); await espera(400); await p.setViewportSize({ width: v.height, height: v.width }); await espera(600); await foto(p, "8-girou"); e = await segura(p, [await onde(p, "A")]); certo(`${nome}: com a página girada, o A chega: ${e.b}`, e.b === A); await p.setViewportSize(v);
    // outro jogo: entra sozinho, na mesma posição
    await ordem("reinicia 0"); for (let i = 0; i < 40 && !(e = await estado()).ligado; i++) await espera(300); await espera(900); e = await estado(); certo(`${nome}: no jogo seguinte entrou sozinho, na mesma posição: ${e.m}`, e.ligado && perto(e.m.slice(0, 3), [0, -9.8, 0], .35));
    // sair e entrar de novo registra outra
    await botao(p, "Sair").tap(); await espera(400); certo(`${nome}: saiu`, !(await estado()).ligado); await p.evaluate(() => { window.__m = [0, 1, 9.75, 0, 0, 0]; }); await espera(600); await botao(p, "Entrar").tap(); await espera(1200); e = await estado(); certo(`${nome}: entrou de novo, e a posição é a nova: ${e.m}`, e.ligado && perto(e.m.slice(0, 3), [0, 0, 9.8], .2));
    await p.close(); await espera(700);

    // ---- o GamePad, com giro: a posição é a de logo depois de entrar, e a do botão Centro ----
    await ordem("desenho 9"); p = await novo(); await p.goto("https://127.0.0.1:47814/#k=abc123"); if (apple) await botao(p, "Liberar o movimento").tap(); await p.evaluate(() => { window.__m = [8, 0, 5.67, 0, 0, 0]; }); await botao(p, "Entrar").tap(); await espera(3000);
    e = await estado(); certo(`${nome}: o GamePad mira reto depois de entrar: ${e.m}`, perto(e.m.slice(0, 3), [0, 8.49, -4.9], .3)); await foto(p, "9-gamepad");
    await p.evaluate(() => { window.__m = [5, 0, 8.43, 0, 0, 0]; }); await espera(700); e = await estado(); certo(`${nome}: inclinou, e o jogo viu: ${e.m}`, !perto(e.m.slice(0, 3), [0, 8.49, -4.9], .5)); await segura(p, [await onde(p, "Centro")]); await espera(300); e = await estado(); certo(`${nome}: Centro acerta de novo: ${e.m}`, perto(e.m.slice(0, 3), [0, 8.49, -4.9], .3));
    await p.close(); await espera(700);

    // ---- onde o WebSocket não abre ----
    await ordem("desenho 0"); p = await novo("window.WebSocket = class { constructor() { setTimeout(() => this.onclose && this.onclose({}), 50); } close() {} };"); await p.goto("https://127.0.0.1:47814/#k=abc123"); if (apple) await botao(p, "Liberar o movimento").tap(); await botao(p, "Entrar").tap(); await p.locator("#mesa").waitFor(); await espera(1000);
    e = await segura(p, [await onde(p, "A")]); certo(`${nome}: sem WebSocket, os pedidos curtos levam o botão e a força: ${e.b}, ${e.m}`, e.b === A && perto(e.m.slice(0, 3), [0, 0, 9.8], .3));
    await p.close(); for (let i = 0; i < 20 && (await estado()).ligado; i++) await espera(400);

    // ---- o endereço digitado, sem o código QR: a pessoa confere ----
    p = await novo(); await p.goto("http://127.0.0.1:47813/"); await botao(p, "Jogar só com os botões").tap(); const q = linha(); await botao(p, "Entrar").tap(); const c = (await q).split(" ")[1]; await p.locator("#codigo").waitFor(); await foto(p, "91-codigo");
    certo(`${nome}: o mesmo código nas duas telas: ${c}`, await p.locator("#codigo").textContent() === c); await ordem("sim"); await p.locator("#mesa").waitFor({ timeout: 5000 }); certo(`${nome}: depois do sim, entrou`, (await estado()).ligado); await p.close(); await espera(700);
  } catch (x) { certo(`${nome}: parou: ${x}`, false); for (const c of n.contexts()) for (const p of c.pages()) await p.screenshot({ path: `${fotos}/${nome}-parou.png` }).catch(() => {}); }
  await n.close();
}
console.log(`\n${falhas} falha(s)`); j.stdin.write("fim\n"); setTimeout(() => process.exit(0), 500);
