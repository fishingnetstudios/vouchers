import { readFileSync, writeFileSync } from "node:fs";

const file = new URL("./configdoc.json", import.meta.url);
const doc = JSON.parse(readFileSync(file, "utf8"));

// Keep the enum type and its Javadoc link. DocGen hides empty constant lists.
for (const type of Object.values(doc.types)) {
  if (type.kind === "enum" && type.name === "org.bukkit.Material") {
    type.constants = [];
  }
}

writeFileSync(file, JSON.stringify(doc));
