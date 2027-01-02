package tel.schich.libdatachannel;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class NativeDownloadTest {
    private static final byte[] LIBRARY = {1, 2, 3, 4};

    @TempDir
    Path directory;
    private final AtomicInteger requests = new AtomicInteger();
    private volatile int status = 200;
    private byte[] jar;
    private HttpServer server;
    private Path cache;
    private Path target;

    @BeforeEach
    void serve() throws IOException {
        jar = jar("native/libprobe.so");
        cache = directory.resolve("cache");
        target = directory.resolve("libprobe.so");
        System.setProperty(NativeDownload.CACHE_PROPERTY, cache.toString());
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(status, jar.length);
            try (var body = exchange.getResponseBody()) {
                body.write(jar);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        System.clearProperty(NativeDownload.CACHE_PROPERTY);
        System.clearProperty(NativeDownload.ENABLED_PROPERTY);
    }

    @Test
    void downloadsOnceAndThenUsesTheCache() throws IOException {
        download().extract(target);
        assertArrayEquals(LIBRARY, Files.readAllBytes(target));
        download().extract(target);
        assertEquals(1, requests.get());
        try (var files = Files.list(cache)) {
            assertEquals(1, files.count(), "only the finished download stays");
        }
    }

    @Test
    void replacesADamagedCacheEntry() throws IOException {
        download().extract(target);
        Files.write(cache.resolve(NativeDownload.sha256(jar) + ".jar"), new byte[] {9});
        download().extract(target);
        assertArrayEquals(LIBRARY, Files.readAllBytes(target));
        assertEquals(2, requests.get());
    }

    @Test
    void refusesOtherContentThanTheIndexNames() {
        NativeDownload download = new NativeDownload("test-arch", url(), NativeDownload.sha256(LIBRARY));
        IOException e = assertThrows(IOException.class, () -> download.extract(target));
        assertTrue(e.getMessage().contains("SHA-256"), e.getMessage());
        assertFalse(Files.exists(target));
        assertFalse(Files.exists(cache));
    }

    @Test
    void namesTheUrlWhenTheServerRefuses() {
        status = 404;
        IOException e = assertThrows(IOException.class, () -> download().extract(target));
        assertTrue(e.getMessage().contains(url()) && e.getMessage().contains("404"), e.getMessage());
    }

    @Test
    void loadsWithoutAUsableCache() throws IOException {
        Files.createFile(cache);
        download().extract(target);
        assertArrayEquals(LIBRARY, Files.readAllBytes(target));
    }

    @Test
    void staysOffTheNetworkWhenDisabled() {
        System.setProperty(NativeDownload.ENABLED_PROPERTY, "false");
        IOException e = assertThrows(IOException.class, () -> download().extract(target));
        assertTrue(e.getMessage().contains(NativeDownload.ENABLED_PROPERTY), e.getMessage());
        assertEquals(0, requests.get());
    }

    @Test
    void findsOnlyIndexedArchitectures() throws IOException {
        assertNotNull(NativeDownload.find(NativeDownloadTest.class, "indexed-arch"));
        assertNull(NativeDownload.find(NativeDownloadTest.class, "other-arch"));
    }

    private NativeDownload download() {
        return new NativeDownload("test-arch", url(), NativeDownload.sha256(jar));
    }

    private String url() {
        return "http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort() + "/probe.jar";
    }

    private static byte[] jar(String entry) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(LIBRARY);
        }
        return bytes.toByteArray();
    }
}
