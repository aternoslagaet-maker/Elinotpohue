package org.example.ronin.serverpackcache;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Map;
import java.util.zip.ZipFile;

public final class PackDownloader {
	private static final int MAX_PACK_BYTES = 262144000;

	private PackDownloader() {
	}

	public static void download(String url, String expectedSha1, Map<String, String> headers, Path target) throws IOException, InterruptedException {
		HttpClient client = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(15))
			.build();

		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofMinutes(5))
			.header("User-Agent", "Minecraft Java/" + versionName())
			.GET();

		headers.forEach(request::header);

		HttpResponse<Path> response = client.send(request.build(), HttpResponse.BodyHandlers.ofFile(target.toFile().toPath()));
		if (response.statusCode() / 100 != 2) {
			throw new IOException("HTTP " + response.statusCode() + " for " + url);
		}

		Path body = response.body();

		if (Files.size(body) > MAX_PACK_BYTES) {
			throw new IOException("Pack exceeds size limit: " + Files.size(body) + " bytes");
		}

		if (expectedSha1 != null) {
			String actual = HashUtil.sha1Hex(body);

			if (!expectedSha1.equalsIgnoreCase(actual)) {
				throw new IOException("SHA-1 mismatch: expected " + expectedSha1 + ", got " + actual);
			}
		}

		try (ZipFile zip = new ZipFile(body.toFile())) {
			if (zip.getEntry("pack.mcmeta") == null) {
				throw new IOException("Downloaded pack is not a valid resource pack (pack.mcmeta missing)");
			}
		}

		if (!body.equals(target)) {
			Files.move(body, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static String versionName() {
		try {
			return net.minecraft.SharedConstants.getGameVersion().name();
		} catch (Throwable e) {
			return "unknown";
		}
	}
}
