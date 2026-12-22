package de.autobot;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

final class DlNet {
    static final long MAX_FILE = 50L * 1024 * 1024;
    static final long MAX_TEXT = 20L * 1024 * 1024;
    static final long MAX_ICON = 2L * 1024 * 1024;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private DlNet() {}

    static byte[] get(String url, long maxBytes) throws Exception {
        URI uri = URI.create(url);
        String scheme = uri.getScheme();
        if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("Nur http/https erlaubt");
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "SchematicDownloader/2.0")
                .header("Accept", "application/vnd.github+json, */*")
                .GET();
        String token = DlConfig.get().githubToken;
        if (token != null && !token.isBlank() && "api.github.com".equalsIgnoreCase(uri.getHost())) {
            b.header("Authorization", "Bearer " + token.trim());
        }
        HttpResponse<InputStream> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        int code = r.statusCode();
        if (code == 403 || code == 429) {
            r.body().close();
            throw new IllegalStateException("GitHub-Limit erreicht (HTTP " + code + "), warte kurz oder trage ein Token in config/schematicdl.json ein");
        }
        if (code != 200) {
            r.body().close();
            throw new IllegalStateException("HTTP " + code);
        }
        try (InputStream in = r.body()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) throw new IllegalStateException("Datei zu gross");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    static String getString(String url) throws Exception {
        return new String(get(url, MAX_TEXT), StandardCharsets.UTF_8);
    }
}
