package com.metaarch.catalog.media;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media/drive")
public class DriveImageController {
  private static final int MAX_BYTES = 10 * 1024 * 1024;
  private static final int MAX_REDIRECTS = 5;
  private static final Pattern DRIVE_TOKEN = Pattern.compile("[A-Za-z0-9_-]{10,200}");
  private final HttpClient client = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(5))
      .followRedirects(HttpClient.Redirect.NEVER)
      .build();

  @GetMapping("/{fileId}")
  public ResponseEntity<byte[]> getImage(@PathVariable String fileId,
      @RequestParam(name = "resourceKey", required = false) String resourceKey) {
    if (!DRIVE_TOKEN.matcher(fileId).matches()
        || (resourceKey != null && !resourceKey.isBlank() && !DRIVE_TOKEN.matcher(resourceKey).matches())) {
      return ResponseEntity.badRequest().build();
    }

    String query = "export=download&id=" + encode(fileId);
    if (resourceKey != null && !resourceKey.isBlank()) query += "&resourcekey=" + encode(resourceKey);
    URI current = URI.create("https://drive.google.com/uc?" + query);
    for (int attempt = 0; attempt <= MAX_REDIRECTS; attempt++) {
      if (!isAllowedGoogleHost(current)) return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
      HttpRequest request = HttpRequest.newBuilder(current)
          .timeout(Duration.ofSeconds(20))
          .header("Accept", "image/*")
          .GET().build();
      HttpResponse<InputStream> response;
      try {
        response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
      } catch (InterruptedException error) {
        Thread.currentThread().interrupt();
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
      } catch (IOException error) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
      }

      int status = response.statusCode();
      if (status >= 300 && status < 400) {
        try (InputStream ignored = response.body()) {
          String location = response.headers().firstValue("Location").orElse(null);
          if (location == null || attempt == MAX_REDIRECTS) return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
          current = current.resolve(location);
        } catch (IOException error) {
          return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
        continue;
      }

      try (InputStream body = response.body()) {
        if (status != 200) return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        if (!contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
          return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).build();
        }
        long length = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
        if (length > MAX_BYTES) return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        byte[] bytes = body.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        MediaType mediaType = MediaType.parseMediaType(contentType.split(";", 2)[0].trim());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentLength(bytes.length);
        headers.setCacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic());
        headers.set("X-Content-Type-Options", "nosniff");
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
      } catch (IOException | IllegalArgumentException error) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
      }
    }
    return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
  }

  private static boolean isAllowedGoogleHost(URI uri) {
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) return false;
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    return host.equals("drive.google.com") || host.equals("drive.usercontent.google.com")
        || host.endsWith(".googleusercontent.com");
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
