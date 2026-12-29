# Vouchers configuration reference

Use Java 21, Maven, Node.js 24 and pnpm 12.29.0. Download the
[ConfigDoc CLI 2.0.1 JAR](https://github.com/fishingnetstudios/config/releases/download/v2.0.1/config-configdoc-cli-2.0.1.jar).
Authenticate pnpm with `pnpm login --registry=https://npm.pkg.github.com`.

From the repository root, build the plugin and export the schemas.

```sh
mvn verify dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
cd configdoc
java -jar /path/to/config-configdoc-cli-2.0.1.jar --config configdoc.export.json
node filter-material.mjs
pnpm install --frozen-lockfile
pnpm run docs:build
pnpm run docs:preview
```

The filter removes only the list of `org.bukkit.Material` constants. The
Material type, its Javadoc link and all other enum values remain available.

The export uses the compiled settings, messages and voucher classes. The test
factory registers both voucher formats without starting a Paper server.
Regenerate `configdoc.json` after changing the Java schemas. Both the JSON and
`dist/` are generated locally and in CI.

## GitHub Actions

Set **Settings → Pages → Source** to **GitHub Actions**. Give this repository
read access to Ghe, Config, and the Config DocGen static and core packages.
Alternatively, set `PACKAGES_USER` and `PACKAGES_TOKEN` to a GitHub username
and a classic token with `read:packages` and access to those packages.

Every branch and tag push except the generated `gh-pages` branch publishes
the site at the repository's Pages path. Each publication replaces the
contents of `gh-pages` with `dist/` and preserves branch history.
