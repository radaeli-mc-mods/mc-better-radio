import assert from "node:assert/strict";
import fs from "node:fs/promises";
import path from "node:path";
import os from "node:os";
import { createRequire } from "node:module";
import { spawnSync } from "node:child_process";
import { kitRoot, localRoot } from "./shared.mjs";

const require = createRequire(path.join(kitRoot, "package.json"));
const { chromium } = require("playwright");
const sharp = require("sharp");
const manifest = JSON.parse(await fs.readFile(path.join(localRoot, "manifests/mod.json"), "utf8"));
const ids = ["logo", "listening", "discovery"];
assert.deepEqual(Object.keys(manifest.sections), ids);
const output = path.resolve(localRoot, "manifests", manifest.outputDir);
const preview = await fs.readFile(path.join(output, "preview.html"), "utf8");
assert.ok(!/<(?:img|link|script)[^>]+(?:src|href)=["']https?:/i.test(preview), "Preview must work offline");
const browser = await chromium.launch();
try {
  const page = await browser.newPage();
  await page.setContent(preview);
  await page.evaluate(async () => {
    await document.fonts.ready;
    await Promise.all([...document.images].map(i => i.decode()));
  });
  assert.equal(await page.locator("section.card").count(), 3);
  assert.equal(await page.locator("article").count(), 4);
  assert.equal(await page.locator('img:not([alt]), img[alt=""]').count(), 0);
  assert.ok(await page.evaluate(() => document.fonts.check("31px Shantell")));
  for (const width of [1648, 848, 480]) {
    await page.setViewportSize({ width, height: 1000 });
    const overflow = await page.evaluate(() =>
      [...document.querySelectorAll("section, article, h1, h2, p, li")]
        .filter(e => e.scrollWidth > e.clientWidth + 1)
        .map(e => e.tagName + ": " + e.textContent.slice(0, 60)));
    assert.deepEqual(overflow, [], `Preview overflow at ${width}px`);
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `Page overflow at ${width}px`);
  }
} finally {
  await browser.close();
}

const strips = [];
for (const id of ids) {
  const file = path.join(output, `${id}.png`);
  const metadata = await sharp(file).metadata();
  assert.equal(metadata.width, 1600, `${id}: expected full-size export`);
  assert.ok(metadata.height > 250, `${id}: empty export`);
  const input = await sharp(file).resize({ width: 800 }).png().toBuffer();
  strips.push({ input, height: (await sharp(input).metadata()).height });
  console.log(`${id}: ${metadata.width} x ${metadata.height}`);
}
let top = 0;
const layers = strips.map(({ input, height }) => {
  const layer = { input, left: 0, top };
  top += height + 16;
  return layer;
});
await sharp({ create: { width: 800, height: top - 16, channels: 4, background: "#101519" } })
  .composite(layers).png().toFile(path.join(output, "contact-sheet.png"));

// Exercise the consumer wrapper from another working directory, including CLI overrides.
const temporary = await fs.mkdtemp(path.join(os.tmpdir(), "better-radio-media-kit-"));
try {
  const run = spawnSync(process.execPath,
    [path.join(localRoot, "cli.mjs"), "render", "--section", "logo", "--width", "1000", "--scale", "0.5", "--output-dir", temporary],
    { cwd: os.tmpdir(), encoding: "utf8", env: { ...process.env, MEDIA_KIT_HOME: kitRoot } });
  assert.equal(run.status, 0, run.stderr || run.error?.message);
  assert.equal((await sharp(path.join(temporary, "logo.png")).metadata()).width, 500);
} finally {
  await fs.rm(temporary, { recursive: true, force: true });
}
console.log("Media kit verified: offline preview, responsive layout and portable CLI.");
