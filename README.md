# mill-flyway

A Mill 1.x plugin for running [Flyway](https://flywaydb.org/) database migrations directly from your Mill build.

## Usage

### 1. Configure GitHub Packages credentials for Coursier

GitHub Packages requires authentication to download Maven artifacts. Create `~/.config/coursier/credentials.properties` (Linux) or `~/Library/Application Support/Coursier/credentials.properties` (macOS):

```properties
github.host=maven.pkg.github.com
github.username=<your-github-username>
github.password=<your-github-pat-with-read:packages>
```

Or pass credentials via the `COURSIER_CREDENTIALS` environment variable:

```bash
export COURSIER_CREDENTIALS="maven.pkg.github.com <your-github-username>:<your-github-pat>"
```

### 2. Add the plugin to `build.mill`

```scala
//| repositories: ["https://maven.pkg.github.com/rocketpants-io/mill-flyway"]
//| mvnDeps: ["io.rocketpants::mill-flyway::0.2.0"]

package build

import mill.*, scalalib.*
import io.rocketpants.flyway.FlywayModule

object app extends ScalaModule, FlywayModule {
  def scalaVersion = "3.7.3"

  def flywayUrl = Task { "jdbc:postgresql://localhost:5432/mydb" }
  def flywayUser = Task { "postgres" }
  def flywayPassword = Task { "postgres" }
  def flywayDriverDeps = Task {
    Seq(mvn"org.postgresql:postgresql:42.7.4")
  }
}
```

### 3. Run Flyway commands

```bash
mill app.flywayMigrate   # Run pending migrations
mill app.flywayInfo      # Show migration status
mill app.flywayValidate  # Validate migrations
mill app.flywayBaseline  # Baseline existing database
mill app.flywayClean     # Clean database (dangerous!)
mill app.flywayRepair    # Repair schema history
```

## Publishing

Push a version tag (e.g. `v0.1.0`) to trigger the GitHub Actions workflow, or publish locally:

```bash
export MILL_MAVEN_USERNAME=<your-github-username>
export MILL_MAVEN_PASSWORD=<your-github-pat-with-write:packages>
./mill mill.javalib.MavenPublishModule/publishAll \
  --releaseUri https://maven.pkg.github.com/rocketpants-io/mill-flyway \
  --snapshotUri https://maven.pkg.github.com/rocketpants-io/mill-flyway
```
