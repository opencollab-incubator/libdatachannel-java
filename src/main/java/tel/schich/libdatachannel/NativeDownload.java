package tel.schich.libdatachannel;

import org.eclipse.jdt.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A native that is published, but left out of the arch-detect bundle to keep it small. The bundle's index pins each
 * by its SHA-256, so neither the server nor the cache is trusted.
 */
final class NativeDownload {
    static final String INDEX = "/libdatachannel-java-downloads.properties";
    static final String ENABLED_PROPERTY = "libdatachannel.download";
    static final String CACHE_PROPERTY = "libdatachannel.download.cache";

    private static final Logger LOGGER = LoggerFactory.getLogger(NativeDownload.class);
    private static final int MAX_SIZE = 64 << 20;

    private final String arch;
    private final String url;
    private final String sha256;

    NativeDownload(String arch, String url, String sha256) {
        this.arch = arch;
        this.url = url;
        this.sha256 = sha256;
    }

    /** The download for this architecture, or null when none is published. */
    static @Nullable NativeDownload find(Class<?> base, String arch) throws IOException {
        try (InputStream stream = base.getResourceAsStream(INDEX)) {
            if (stream == null) {
                return null;
            }
            Properties index = new Properties();
            index.load(stream);
            String url = index.getProperty(arch + ".url");
            return url == null ? null : new NativeDownload(arch, url, index.getProperty(arch + ".sha256"));
        }
    }

    /** Extracts the library named like the target, from the cache when it is there. */
    void extract(Path target) throws IOException {
        if (!Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"))) {
            throw new IOException("the native library for " + arch + " is not bundled, and -D" + ENABLED_PROPERTY
                    + "=false keeps it from being downloaded from " + url);
        }
        try (ZipInputStream jar = new ZipInputStream(new ByteArrayInputStream(jar()))) {
            for (ZipEntry entry = jar.getNextEntry(); entry != null; entry = jar.getNextEntry()) {
                if (entry.getName().equals("native/" + target.getFileName())) {
                    Files.copy(jar, target, StandardCopyOption.REPLACE_EXISTING);
                    return;
                }
            }
        }
        throw new IOException(url + " contains no native/" + target.getFileName());
    }

    private byte[] jar() throws IOException {
        Path cached = cacheDirectory().resolve(sha256 + ".jar");
        if (Files.isRegularFile(cached)) {
            byte[] jar = Files.readAllBytes(cached);
            if (sha256(jar).equals(sha256)) {
                return jar;
            }
            LOGGER.warn("{} is damaged, downloading it again", cached);
        }
        LOGGER.info("Downloading the native library for {} from {}", arch, url);
        byte[] jar;
        try {
            jar = download();
        } catch (IOException e) {
            throw new IOException("could not download the native library for " + arch + " from " + url + ": " + e, e);
        }
        String actual = sha256(jar);
        if (!actual.equals(sha256)) {
            throw new IOException(url + " has the SHA-256 " + actual + " instead of " + sha256);
        }
        store(jar, cached);
        return jar;
    }

    private byte[] download() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(30_000);
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP status " + status);
            }
            try (InputStream body = connection.getInputStream()) {
                return body.readNBytes(MAX_SIZE);
            }
        } finally {
            connection.disconnect();
        }
    }

    /** The library loads without the cache too, it is only downloaded again next time. */
    private static void store(byte[] jar, Path cached) {
        try {
            Files.createDirectories(cached.getParent());
            Path partial = Files.createTempFile(cached.getParent(), "download-", ".part");
            try {
                Files.write(partial, jar);
                Files.move(partial, cached, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(partial);
            }
        } catch (IOException e) {
            LOGGER.warn("Could not keep the downloaded native library at {}", cached, e);
        }
    }

    private static Path cacheDirectory() {
        String directory = System.getProperty(CACHE_PROPERTY);
        return directory != null ? Path.of(directory)
                : Path.of(System.getProperty("user.home"), ".cache", "libdatachannel-java");
    }

    static String sha256(byte[] content) {
        try {
            StringBuilder hex = new StringBuilder(64);
            for (byte b : MessageDigest.getInstance("SHA-256").digest(content)) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
