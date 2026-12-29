import { defineConfig } from "@fishingnetstudios/config-docgen-static";

export default defineConfig({
  title: "Vouchers Configuration Reference",
  input: "./configdoc.json",
  outDir: "./dist",
  theme: { preset: "neutral", appearance: "system" },
  javadoc: {
    sources: [
      { package: "org.bukkit", base: "https://jd.papermc.io/paper/1.21.4/" },
      { package: "java", base: "https://docs.oracle.com/en/java/javase/21/docs/api/", module: "java.base" },
    ],
  },
});
