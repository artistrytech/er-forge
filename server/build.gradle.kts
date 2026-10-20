import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

plugins {
    java
    id("com.gradleup.shadow") version "8.3.8"
}

/*
 * リリースバージョンはリポジトリ直下の VERSION が単一の真実源。
 * viewer/vite.config.ts も同じファイルを読み、index.html に焼き込む
 * （静的モードにはサーバーが居ないため、ビューア側は自前で版を持つしかない）。
 *
 * リリースビルド（build-dist.bat / build-dist.sh）だけが ERD_RELEASE=1 を立てて確定版になる。
 * それ以外の手元ビルドは -dev を付け、リリース済みの版と見分けが付くようにする。
 */
val releaseBuild = providers.environmentVariable("ERD_RELEASE").orNull == "1"
version = file("../VERSION").readText().trim() + if (releaseBuild) "" else "-dev"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    implementation("io.javalin:javalin:6.7.0")
    implementation("org.slf4j:slf4j-simple:2.0.17")

    // 自動レイアウト（H-07 / H-08）。layered アルゴリズムのメタデータは
    // ServiceLoader で発見されるため、shadowJar 側の mergeServiceFiles が必須
    implementation("org.eclipse.elk:org.eclipse.elk.core:0.10.0")
    implementation("org.eclipse.elk:org.eclipse.elk.alg.layered:0.10.0")

    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // JDBC 標準内省（層1）の検証用。H2 と SQLite はプロセス内で完結するため常時実行できる。
    // MySQL / SQL Server / Oracle は dev-db の docker compose に接続して検証する（未起動なら skip）。
    // MySQL だけは層2（MysqlEnhancer）の検証も兼ねる。
    // これらのドライバは配布物には同梱しない（利用者が逆生成画面からダウンロードして
    // drivers/ に置く。§7.2）。サーバー本体は drivers/*.jar を URLClassLoader で読むため、
    // implementation に入れてはならない。ここで検証したバージョンを DriverCatalog の既定にする。
    testImplementation("com.h2database:h2:2.2.224")
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    testImplementation("com.mysql:mysql-connector-j:9.1.0")
    testImplementation("com.microsoft.sqlserver:mssql-jdbc:12.8.1.jre11")
    testImplementation("com.oracle.database.jdbc:ojdbc11:23.5.0.24.07")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("fixtures.dir", file("../fixtures").absolutePath)
    // Host 検証（§8.5）のテストで Host ヘッダを差し替えるため。JDK の HttpClient は
    // 既定で Host を制限ヘッダとして拒否する（HostGuardTest）
    systemProperty("jdk.httpclient.allowRestrictedHeaders", "host")
    // 追加 DB 検証用の DDL 置き場（Phase 7）。SQL Server / Oracle のテストは
    // dev-db の docker compose に接続し、ここの DDL を流してから内省する。
    systemProperty("devdb.dir", file("../dev-db").absolutePath)
}

// golden fixture の再生成（出力を目視確認してコミットする。CI では実行しない）
tasks.register<JavaExec>("generateFixtures") {
    group = "verification"
    description = "Regenerate golden fixtures under ../fixtures"
    mainClass = "erd.core.tools.GenerateFixtures"
    classpath = sourceSets["test"].runtimeClasspath
    args(file("../fixtures").absolutePath)
}

// 同梱サンプルデータの再生成（dev-db の PostgreSQL 初期スキーマ → resources/erd-sample。
// 出力をコミットする）。入力は dev-db の 000_init.sql と共用で、二重管理を避けている
tasks.register<JavaExec>("generateSampleData") {
    group = "build"
    description = "Regenerate bundled sample data from dev-db/postgresql/migrations/000_init.sql"
    mainClass = "erd.core.tools.GenerateSampleData"
    classpath = sourceSets["test"].runtimeClasspath
    args(
        file("../dev-db/postgresql/migrations/000_init.sql").absolutePath,
        file("src/main/resources/erd-sample").absolutePath,
    )
}

// ------------------------------------------------------------------ 開発用の起動

// 開発用サーバー: gradlew devServer（ビューアは別ターミナルで npm run dev:server）
//
// プロジェクトディレクトリ（＝設計書 §3.3 の erd/）として ../dev/ を使う。
// 初回は data/ が空なのでブートストラップ画面が出る（サンプル取り込みですぐ試せる）。
// JDBC ドライバを使うなら dev/drivers/ に jar を置く。
//
// index.html はここからは配信しない（vite dev が配信し、/__erd と /data をここへプロキシする）。
// トークンは vite 側が URL に埋められるよう固定する（Main の ERD_TOKEN。127.0.0.1 限定は不変）。
//
// 「閲覧用 ZIP を書き出す」は ZIP に index.html を入れるが、dev/ には無い。ビルド済みの
// ../viewer/dist/index.html を ERD_VIEWER_INDEX で指す（先に npm run build が必要。
// 無ければ書き出しはその旨のメッセージで失敗する）。
//
// 注意: ここを /** ... */ の KDoc にしないこと。Kotlin のブロックコメントは入れ子になるため、
// 本文に "drivers/*.jar" のような /* を含む文字列があると、そこから内側のコメントが開き、
// 閉じ */ は内側を閉じるだけになる。以降のスクリプト全体が静かにコメント化され、
// 構文エラーも出ないままタスクが丸ごと消える（実際にこれを踏んだ）。
val devDir = file("../dev")

tasks.register<JavaExec>("devServer") {
    group = "application"
    description = "Starts the development server (data: ../dev/, viewer: npm run dev:server)"
    mainClass = "erd.web.Main"
    classpath = sourceSets["main"].runtimeClasspath
    workingDir = devDir
    environment("ERD_NO_BROWSER", "1")
    environment("ERD_TOKEN", System.getenv("ERD_TOKEN") ?: "erd-dev")
    environment("ERD_VIEWER_INDEX", file("../viewer/dist/index.html").absolutePath)
    System.getenv("ERD_PORT")?.let { environment("ERD_PORT", it) }
    doFirst {
        devDir.resolve("drivers").mkdirs()
    }
}

// ---------------------------------------------------------------- 配布物（§3.1）

tasks.shadowJar {
    archiveFileName = "erd-server.jar"
    manifest {
        // Implementation-* は AppVersion が Package 経由で読む（GET /__erd/health の appVersion）
        attributes(
            "Main-Class" to "erd.web.Main",
            "Implementation-Title" to "erd-server",
            "Implementation-Version" to project.version.toString(),
        )
    }
    mergeServiceFiles()
}

// ビューアのビルド（vite）。配布物の index.html を作る
val npmBuild = tasks.register<Exec>("npmBuild") {
    group = "build"
    description = "Build viewer (single-file index.html) via npm"
    workingDir = file("../viewer")
    // 版の付け方を jar と揃える（vite.config.ts が同じ VERSION を読む）
    environment("ERD_RELEASE", if (releaseBuild) "1" else "0")
    val isWindows = System.getProperty("os.name").lowercase().contains("win")
    commandLine(if (isWindows) listOf("cmd", "/c", "npm", "run", "build")
                else listOf("npm", "run", "build"))
}

val viewerIndex = file("../viewer/dist/index.html")

// erd.version: 展開先 erd/ で使う版の固定。利用者のリポジトリには erd-server.jar・index.html を
// コミットさせず、このファイルだけをコミットさせる。setup.bat / setup.sh が url から 2 つを取得し、
// ここに書いた SHA-256 と一致したときだけ配置する（全員が同じバイナリを使う保証もこのハッシュが持つ）。
// url は GitHub Releases のタグ v<version> のダウンロード先。社内ミラーへ向けたい場合は利用者が書き換えられる。
// コメントは ASCII に限る（Windows PowerShell 5.1 などが UTF-8 を CP932 と読み違えて保存し直すと、
// 多バイトのコメント行が次の行を巻き込み、setup.bat が version を読めなくなる）
val versionPin = tasks.register("versionPin") {
    group = "build"
    description = "Write erd.version (pinned version and SHA-256 of erd-server.jar / index.html)"
    dependsOn(npmBuild)
    val jar = tasks.shadowJar.flatMap { it.archiveFile }
    val out = layout.buildDirectory.file("version-pin/erd.version")
    val appVersion = project.version.toString()
    inputs.file(jar)
    inputs.file(viewerIndex)
    inputs.property("version", appVersion)
    outputs.file(out)
    doLast {
        fun sha256(f: File) = MessageDigest.getInstance("SHA-256")
            .digest(f.readBytes()).joinToString("") { "%02x".format(it) }
        out.get().asFile.writeText(
            """
            |# ERForge version used in this directory. Commit this file.
            |# erd-server.jar and index.html are not committed: setup.bat / setup.sh (also run by
            |# erd.bat / erd.sh) download them from url and keep them only if the SHA-256 matches.
            |# To upgrade, extract the new release ZIP over this directory and commit this file.
            |version=$appVersion
            |url=https://github.com/artistrytech/er-forge/releases/download/v$appVersion
            |erd-server.jar=${sha256(jar.get().asFile)}
            |index.html=${sha256(viewerIndex)}
            |""".trimMargin()
        )
    }
}

/**
 * 配布 ZIP の組み立て（設計書 §3.1）。同梱版と軽量版の 2 種類を作る。
 *   ERForge-<version>.zip       同梱版。erd-server.jar・index.html を含み、展開してすぐ（オフラインでも）使える
 *   ERForge-<version>-lite.zip  軽量版。本体 2 ファイルを含まず、初回の setup が GitHub Releases から取得する
 *   ├── erd-server.jar / index.html （同梱版のみ）
 *   ├── erd.sh / erd.bat / setup.sh / setup.bat / README.md
 *   ├── erd.version     （使う版と erd-server.jar・index.html の SHA-256。versionPin が生成する）
 *   ├── THIRD-PARTY-NOTICES.txt （同梱 OSS の著作権・ライセンス表示。distribution/ の固定ファイル）
 *   ├── .gitignore / .gitattributes （展開先 erd/ の Git 運用設定。distribution/ の固定ファイル。
 *                         Ant の既定除外に入っているため settings.gradle.kts で除外を外している）
 *   └── drivers/        （空。README のみ。JDBC ドライバは逆生成画面から
 *                         各自ダウンロードするか、手動で jar を置く。§7.2）
 * 実行: gradlew releaseAssets → ../build-dist/<タイムスタンプ>/ の 4 ファイルを GitHub Releases（タグ v<version>）に手動アップロード
 *
 * ファイル名にはアプリ名と版を入れる。手元にもダウンロード先にも複数の版が並ぶため、
 * ファイル名だけでどの版か分かる必要がある。版は VERSION（唯一の真実源）由来で、
 * リリースビルド以外は -dev が付く（例 ERForge-0.1.0-dev.zip）。
 *
 * ドライバを同梱しないのは意図的: (1) 再配布に伴うライセンス問題（MySQL は GPL、
 * Oracle は proprietary）を避け、(2) ZIP を小さく保つ。既定バージョンは DriverCatalog、
 * チーム共有の設定は erd/config.js の drivers に置く（全ワークスペース共通）。
 */
// 同梱版・軽量版に共通の中身（本体 2 ファイル以外）
val distCommon = copySpec {
    from(versionPin)
    from("../distribution") {
        filesMatching(listOf("erd.sh", "setup.sh")) {
            permissions { unix("rwxr-xr-x") }
        }
    }
}

val packageDist = tasks.register<Zip>("packageDist") {
    group = "build"
    description = "Assemble the release ZIP (bundled) under build/dist"
    dependsOn(tasks.shadowJar, npmBuild)
    archiveBaseName = "ERForge"
    archiveVersion = project.version.toString()
    destinationDirectory = layout.buildDirectory.dir("dist")
    from(tasks.shadowJar.flatMap { it.archiveFile })
    from(viewerIndex)
    with(distCommon)
}

val packageDistLite = tasks.register<Zip>("packageDistLite") {
    group = "build"
    description = "Assemble the release ZIP (lite, without erd-server.jar / index.html) under build/dist"
    archiveBaseName = "ERForge"
    archiveVersion = project.version.toString()
    archiveClassifier = "lite"
    destinationDirectory = layout.buildDirectory.dir("dist")
    with(distCommon)
}

// GitHub Releases にアップロードするファイルを ../build-dist/<yyyyMMdd-HHmmss>/ に揃える（Git 管理外）。
// ビルドごとに別ディレクトリにするのは、過去に作ったリリース物を上書きしないため。
// ZIP 2 種類に加えて erd-server.jar と index.html を単体で置くのは、setup.bat / setup.sh が
// erd.version の url からこの 2 つを個別にダウンロードするため（軽量版の初回と、pull したメンバーが使う）
tasks.register<Sync>("releaseAssets") {
    group = "build"
    description = "Collect the files to upload to GitHub Releases under ../build-dist/<timestamp>"
    dependsOn(npmBuild)
    val outDir = file("../build-dist/" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")))
    from(packageDist)
    from(packageDistLite)
    from(tasks.shadowJar.flatMap { it.archiveFile })
    from(viewerIndex)
    into(outDir)
    doLast {
        logger.lifecycle("release files: ${outDir.canonicalPath}")
    }
}
