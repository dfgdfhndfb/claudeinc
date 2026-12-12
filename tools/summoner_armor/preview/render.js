// Renders armour previews and icons with Playwright's Chromium (WebGL):
// node render.js <shaderDir> <config.json> <out>  (writes <out>.json: a list of PNG data URLs, one per view)
const { chromium } = require('playwright');
const fs = require('fs'); const path = require('path');
const [shaderDir, cfgPath, outPath] = process.argv.slice(2);
const cfg = JSON.parse(fs.readFileSync(cfgPath, 'utf8'));
cfg.shaders = {};
for (const f of fs.readdirSync(shaderDir)) if (/\.(vsh|fsh)$/.test(f)) cfg.shaders[f] = fs.readFileSync(path.join(shaderDir, f), 'utf8');
for (const [k, p] of Object.entries(cfg.textures)) cfg.textures[k] = 'data:image/png;base64,' + fs.readFileSync(p).toString('base64');
cfg.data = JSON.parse(fs.readFileSync(cfg.dataPath, 'utf8'));
(async () => {
  const browser = await chromium.launch({args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader']});
  const page = await browser.newPage();
  await page.goto('file://' + path.resolve(__dirname, 'armor.html'));
  const views = cfg.views;
  const images = [];
  for (const v of views) {
    const out = await page.evaluate(c => window.renderArmor(c), {...cfg, ...v});
    if (out.log.length) { console.log(out.log.join('\n')); }
    if (out.image) images.push(out.image);
  }
  fs.writeFileSync(outPath + '.json', JSON.stringify(images));
  await browser.close();
})();
