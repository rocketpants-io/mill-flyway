package io.rocketpants.flyway

import mill.*
import mill.scalalib.*
import mill.api.PathRef

import org.flywaydb.core.Flyway
import org.flywaydb.core.api.MigrationVersion
import org.flywaydb.core.internal.info.MigrationInfoDumper

/** Mill plugin for Flyway database migrations.
  *
  * Runs Flyway directly in the Mill build process (no separate CLI needed).
  *
  * Usage:
  *   1. Extend FlywayModule in your module
  *   2. Override flywayUrl, flywayUser, flywayPassword
  *   3. Override flywayDriverDeps to include your JDBC driver
  *   4. Run: `mill myModule.flywayMigrate`
  *
  * Commands:
  *   - flywayMigrate   : Run pending migrations
  *   - flywayInfo      : Show migration status
  *   - flywayValidate  : Validate migrations
  *   - flywayBaseline  : Baseline existing database
  *   - flywayClean     : Clean database (dangerous!)
  *   - flywayRepair    : Repair schema history
  */
trait FlywayModule extends JavaModule {

  /** JDBC URL for the database. Required. */
  def flywayUrl: T[String]

  /** Database username. */
  def flywayUser: T[String] = Task { "" }

  /** Database password. */
  def flywayPassword: T[String] = Task { "" }

  /** Migration file locations. Defaults to db/migration in resources. */
  def flywayFileLocations: T[Seq[PathRef]] = Task {
    resources().map(pr => PathRef(pr.path / "db" / "migration", pr.quick))
  }

  /** JDBC driver dependencies. Override this to add your database driver. */
  def flywayDriverDeps: T[Seq[Dep]]

  /** Whether to disable the clean command (recommended for production). */
  def flywayCleanDisabled: T[Boolean] = Task { false }

  /** Resolve JDBC driver classpath. */
  def flywayJdbcClasspath: T[Seq[PathRef]] = Task {
    defaultResolver().classpath(flywayDriverDeps())
  }

  /** Create a classloader with the JDBC driver. */
  def flywayClassloader: Worker[java.net.URLClassLoader] = Task.Worker {
    val urls = flywayJdbcClasspath().map(_.path.toIO.toURI.toURL).toArray
    new java.net.URLClassLoader(urls, getClass.getClassLoader)
  }

  /** Wrapper for Flyway that implements AutoCloseable for Worker compatibility. */
  class FlywayWorker(val flyway: Flyway) extends AutoCloseable {
    override def close(): Unit = ()
  }

  /** Create and cache the Flyway instance. */
  def flywayInstance: Worker[FlywayWorker] = Task.Worker {
    val locations = flywayFileLocations()
      .filter(pr => os.exists(pr.path))
      .map(pr => "filesystem:" + pr.path.toString)

    val config = Flyway
      .configure(flywayClassloader())
      .dataSource(flywayUrl(), flywayUser(), flywayPassword())
      .cleanDisabled(flywayCleanDisabled())

    val configWithLocations = if (locations.nonEmpty) {
      config.locations(locations*)
    } else {
      config
    }

    new FlywayWorker(configWithLocations.load())
  }

  /** Run all pending migrations. */
  def flywayMigrate(): Command[Unit] = Task.Command {
    val result = flywayInstance().flyway.migrate()
    Task.log.info(s"Migrations executed: ${result.migrationsExecuted}")
  }

  /** Show migration status. */
  def flywayInfo(): Command[String] = Task.Command {
    val info = flywayInstance().flyway.info()
    val current = info.current()
    val currentSchemaVersion =
      if (current == null) MigrationVersion.EMPTY
      else current.getVersion
    val out =
      s"""Schema version: $currentSchemaVersion
         |${MigrationInfoDumper.dumpToAsciiTable(info.all())}""".stripMargin
    Task.log.info(out)
    out
  }

  /** Validate applied migrations against available ones. */
  def flywayValidate(): Command[Unit] = Task.Command {
    flywayInstance().flyway.validate()
    Task.log.info("Validation successful!")
  }

  /** Baseline an existing database. */
  def flywayBaseline(): Command[Unit] = Task.Command {
    val result = flywayInstance().flyway.baseline()
    Task.log.info(s"Baseline complete: ${result.successfullyBaselined}")
  }

  /** Clean all database objects (dangerous!). */
  def flywayClean(): Command[Unit] = Task.Command {
    val result = flywayInstance().flyway.clean()
    Task.log.info(s"Cleaned ${result.schemasCleaned.size()} schemas")
  }

  /** Repair the schema history table. */
  def flywayRepair(): Command[Unit] = Task.Command {
    flywayInstance().flyway.repair()
    Task.log.info("Repair complete!")
  }
}
