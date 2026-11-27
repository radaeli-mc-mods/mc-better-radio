import path from "node:path";
import { fileURLToPath } from "node:url";

export const localRoot = fileURLToPath(new URL("./", import.meta.url));
export const kitRoot = process.env.MEDIA_KIT_HOME
  ? path.resolve(process.env.MEDIA_KIT_HOME)
  : fileURLToPath(new URL("../../../media-kit/", import.meta.url));
export const radioTheme = path.join(localRoot, "themes", "radio");
