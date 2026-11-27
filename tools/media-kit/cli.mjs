import path from "node:path";
import { pathToFileURL } from "node:url";
import { kitRoot, localRoot, radioTheme } from "./shared.mjs";

if (!process.argv[2] || process.argv[2] === "help") {
  console.log(`Better Radio media kit (Node.js 22+)

  node tools/media-kit/cli.mjs render --all
  node tools/media-kit/cli.mjs render --section listening
  node tools/media-kit/verify.mjs

Output: docs/gallery/media-kit (PNGs and an offline preview.html).
Uses ../media-kit; set MEDIA_KIT_HOME for another installation.
Install dependencies and Chromium in that shared tool.
Supports --manifest, --theme, --width, --scale, --output-dir,
--overrides and --set. Defaults work from any working directory.`);
} else {
  if (!process.argv.includes("--manifest"))
    process.argv.push("--manifest", path.join(localRoot, "manifests/mod.json"));
  if (!process.argv.includes("--theme"))
    process.argv.push("--theme", radioTheme);
  try {
    await import(pathToFileURL(path.join(kitRoot, "cli.mjs")).href);
  } catch (error) {
    console.error(`Media kit: could not load shared tool at ${kitRoot}: ${error.message}`);
    process.exitCode = 1;
  }
}
