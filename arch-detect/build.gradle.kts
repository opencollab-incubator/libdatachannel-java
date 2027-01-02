import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

plugins {
    id("tel.schich.libdatachannel.convention.common")
}

version = rootProject.version

val nativeLibs = configurations.register("nativeLibs")
val downloads = configurations.register("downloads")

dependencies {
    api(rootProject)
    nativeLibs(project(mapOf(
        "path" to rootProject.path,
        "configuration" to Constants.ARCH_DETECT_CONFIG,
    )))
    downloads(project(mapOf(
        "path" to rootProject.path,
        "configuration" to Constants.DOWNLOAD_CONFIG,
    )))
}

fun httpGet(url: String): ByteArray {
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    connection.connectTimeout = 10_000
    connection.readTimeout = 60_000
    if (connection.responseCode != 200) {
        throw GradleException("$url answered with HTTP status ${connection.responseCode}")
    }
    return connection.inputStream.use { it.readBytes() }
}

/** Where the root project's artifacts of this version were just published, up to their classifier. */
fun publishedBase(repository: URI): String {
    val module = "${repository.toString().trimEnd('/')}/${group.toString().replace('.', '/')}/${rootProject.name}/$version"
    if (!version.toString().endsWith("-SNAPSHOT")) {
        return "$module/${rootProject.name}-$version"
    }
    val metadata = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(InputSource(StringReader(httpGet("$module/maven-metadata.xml").decodeToString())))
    fun value(tag: String) = metadata.getElementsByTagName(tag).item(0).textContent
    return "$module/${rootProject.name}-${version.toString().removeSuffix("SNAPSHOT")}${value("timestamp")}-${value("buildNumber")}"
}

// Points the bundle at the natives it leaves out. A snapshot's URL is only known once it is published, so the root
// project goes first. Other builds have nothing to point at, unless they name a base URL to try the download with.
val downloadIndex = tasks.register("generateDownloadIndex") {
    val index = layout.buildDirectory.file("download-index/libdatachannel-java-downloads.properties")
    val base = providers.gradleProperty("libdatachannel.download-base")
    val rootPublications = rootProject.tasks.withType<PublishToMavenRepository>()
    inputs.files(downloads)
    inputs.property("base", base).optional(true)
    outputs.file(index)
    outputs.upToDateWhen { false }
    mustRunAfter(rootPublications)
    doLast {
        val published = rootPublications.firstOrNull { it.state.didWork }?.let { publishedBase(it.repository.url) }
        val prefix = published ?: base.orNull
        val entries = downloads.get().resolvedConfiguration.resolvedArtifacts.sortedBy { it.classifier }.takeIf { prefix != null }.orEmpty()
        index.get().asFile.writeText(entries.joinToString("") { artifact ->
            val url = "$prefix-${artifact.classifier}.jar"
            val content = artifact.file.readBytes()
            if (published != null && !httpGet(url).contentEquals(content)) {
                throw GradleException("$url is not the ${artifact.classifier} native that was just built")
            }
            val sha256 = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
            "${artifact.classifier}.url=$url\n${artifact.classifier}.sha256=$sha256\n"
        })
    }
}

tasks.jar.configure {
    dependsOn(nativeLibs)
    from(downloadIndex)
    for (jar in nativeLibs.get().resolvedConfiguration.resolvedArtifacts) {
        val classifier = jar.classifier ?: continue
        from(zipTree(jar.file)) {
            include("native/*.so")
            include("native/*.dll")
            include("native/*.dylib")
            into(classifier)
        }
    }
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom {
        description = "${rootProject.description} The ${project.name} module bundles all architectures and allows runtime architecture detection."
    }
}
