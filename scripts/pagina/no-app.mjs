// SPDX-License-Identifier: GPL-3.0-or-later
// A página de verdade, num navegador de verdade, com um jogo aberto no Forja do Android virtual. Uso: node no-app.mjs <chromium|webkit> <senha do código QR> <começo das fotos>
import { webkit, chromium, devices } from "playwright";
const [motor, senha, fotos] = process.argv.slice(2), apple = motor === "webkit", espera = ms => new Promise(f => setTimeout(f, ms));
const n = await (apple ? webkit : chromium).launch(), c = await n.newContext({ ...devices[apple ? "iPhone 14" : "Pixel 7"], ignoreHTTPSErrors: true });
await c.addInitScript(`(() => { const E = function DeviceMotionEvent() {}; if (${apple}) E.requestPermission = async () => "granted"; Object.defineProperty(window, "DeviceMotionEvent", { value: E, configurable: true });
  if (location.protocol === "https:") setInterval(() => { const s = ${apple} ? -1 : 1, e = new Event("devicemotion"); Object.defineProperties(e, { accelerationIncludingGravity: { value: { x: 0, y: s, z: s * 9.7 } }, rotationRate: { value: { alpha: 1, beta: 2, gamma: 1 } } }); window.dispatchEvent(e); }, 16); })();`);
const p = await c.newPage(); p.on("pageerror", e => console.log("erro na página: " + e)); const botao = t => p.getByRole("button", { name: t, exact: true });
try {
  await p.goto("https://127.0.0.1:47814/#k=" + senha); if (apple) await botao("Liberar o movimento").tap();
  for (let i = 0; i < 4; i++) {   // entra, sai e entra de novo, como quem muda a posição
    await botao("Entrar").tap({ timeout: 20000 }); await p.locator("#mesa").waitFor({ timeout: 20000 }); await espera(1500); if (i < 3) { await botao("Sair").tap(); await espera(700); }
  }
  console.log("entrou por " + await p.evaluate(() => curto ? "pedidos curtos" : "WebSocket") + ", jogador " + await p.evaluate(() => jogador)); await p.screenshot({ path: fotos + "-pagina.png" });
  const [x, y] = await p.evaluate(() => { let c; for (const q of pecas) for (const u of q.um) if (u.n === "A") c = [(u.r[0] + u.r[2]) / 2, (u.r[1] + u.r[3]) / 2]; const a = c[0] + L.x, b = c[1] + L.y; return giro === 90 ? [innerWidth - b, a] : giro === -90 ? [b, innerHeight - a] : [a, b]; });
  const manda = tipo => p.evaluate(([tipo, x, y]) => { const c = document.getElementById("tela"), t = [{ identifier: 0, clientX: x, clientY: y, target: c }], e = new Event(tipo, { cancelable: true, bubbles: true }); Object.defineProperties(e, { changedTouches: { value: t }, touches: { value: tipo === "touchend" ? [] : t }, targetTouches: { value: tipo === "touchend" ? [] : t } }); c.dispatchEvent(e); }, [tipo, x, y]);
  await manda("touchstart"); await espera(1000); console.log("apertado"); await espera(32000); await manda("touchend"); await espera(500); console.log("soltou, ainda dentro: " + await p.evaluate(() => dentro));
} catch (e) { console.log("parou: " + e); await p.screenshot({ path: fotos + "-parou.png" }).catch(() => {}); }
await n.close(); process.exit(0);
