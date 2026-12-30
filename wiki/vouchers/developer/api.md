# ⚙️ API

## Install the API with Maven

The [Vouchers API](https://github.com/fishingnetstudios/vouchers/packages) is published to GitHub Packages.

Set `PACKAGES_USER` to your GitHub username and `PACKAGES_TOKEN` to a [personal access token (classic) with the `read:packages` scope](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-apache-maven-registry#authenticating-to-github-packages). Add this entry under `<servers>` in `~/.m2/settings.xml` so Maven can read those environment variables.

```xml
<server>
    <id>github-vouchers</id>
    <username>${env.PACKAGES_USER}</username>
    <password>${env.PACKAGES_TOKEN}</password>
</server>
```

Add the repository and dependency to your plugin’s `pom.xml`. Use `provided` because Vouchers supplies the API at runtime.

```xml
<repositories>
    <repository>
        <id>github-vouchers</id>
        <url>https://maven.pkg.github.com/fishingnetstudios/vouchers</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>io.github.fishingnetstudios.vouchers</groupId>
        <artifactId>vouchers-api</artifactId>
        <version>1.2.0</version>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

## Access the API

Call `ApiProvider.getApi()` after Vouchers has enabled and registered its API. Calling it before registration throws `IllegalStateException`.

```java
VouchersApi api = ApiProvider.getApi();
```

Browse the [API source and Javadoc](https://github.com/fishingnetstudios/vouchers/tree/main/api/src/main/java/io/github/fishingnetstudios/vouchers/api) on GitHub.
