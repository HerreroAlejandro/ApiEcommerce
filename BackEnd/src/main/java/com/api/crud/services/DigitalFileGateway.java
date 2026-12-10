package com.api.crud.services;

import com.api.crud.exceptions.ExternalServiceException;
import com.api.crud.services.DigitalDeliveryService.DownloadGrant;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Component;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

@Component
public class DigitalFileGateway {

    private static final int MAX_REDIRECTS = 3;

    @Value("${digital.download.allowed-hosts:}")
    private String allowedHosts = "";

    @Value("${digital.download.max-bytes:104857600}")
    private long maxBytes = 104857600;

    public URI validateSource(String source) {
        try {
            URI uri = URI.create(source);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || host == null
                    || uri.getRawUserInfo() != null
                    || uri.getFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || Arrays.stream(allowedHosts.split(","))
                            .map(String::trim)
                            .noneMatch(value -> !value.isEmpty() && value.equalsIgnoreCase(host))) {
                throw unavailable();
            }
            for (InetAddress address : InetAddress.getAllByName(host)) {
                byte[] bytes = address.getAddress();
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isSiteLocalAddress()
                        || address.isLinkLocalAddress()
                        || address.isMulticastAddress()
                        || (bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc)) {
                    throw unavailable();
                }
            }
            return uri;
        } catch (IllegalArgumentException | UnknownHostException exception) {
            throw unavailable();
        }
    }

    public void stream(DownloadGrant grant, HttpServletResponse response) throws IOException {
        URI source = validateSource(grant.sourceUrl());
        if ("drive.google.com".equalsIgnoreCase(source.getHost())) {
            var file = java.util.regex.Pattern.compile("/file/d/([A-Za-z0-9_-]+)/view/?")
                    .matcher(source.getPath());
            if (file.matches()) {
                source = validateSource("https://drive.usercontent.google.com/download?export=download&id="
                        + file.group(1));
            }
        }
        streamSource(source, grant, response, MAX_REDIRECTS);
        response.flushBuffer();
    }

    private void streamSource(
            URI source, DownloadGrant grant, HttpServletResponse response, int redirectsLeft)
            throws IOException {
        HttpURLConnection connection = openConnection(source);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept-Encoding", "identity");
        try {
            int status = connection.getResponseCode();
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                String location = connection.getHeaderField("Location");
                if (redirectsLeft == 0 || location == null || location.isBlank()) throw unavailable();
                URI target;
                try {
                    target = source.resolve(location);
                } catch (IllegalArgumentException exception) {
                    throw unavailable();
                }
                streamSource(validateSource(target.toString()), grant, response, redirectsLeft - 1);
                return;
            }
            if (status != 200) throw unavailable();
            String type = connection.getContentType();
            if (type != null && type.toLowerCase(Locale.ROOT).contains("text/html"))
                throw unavailable();
            long length = connection.getContentLengthLong();
            if (maxBytes < 1 || length > maxBytes) throw unavailable();
            try (BufferedInputStream input = new BufferedInputStream(connection.getInputStream())) {
                input.mark(8);
                byte[] signature = input.readNBytes(8);
                boolean pdf = startsWith(signature, new byte[] {'%', 'P', 'D', 'F', '-'});
                boolean rar = startsWith(signature, new byte[] {'R', 'a', 'r', '!', 26, 7, 0})
                        || startsWith(signature, new byte[] {'R', 'a', 'r', '!', 26, 7, 1, 0});
                input.reset();
                response.setStatus(HttpServletResponse.SC_OK);
                response.setContentType("application/octet-stream");
                String path = source.getPath();
                boolean declaredPdf = type != null
                        && type.split(";", 2)[0].trim().equalsIgnoreCase("application/pdf");
                String extension = ".bin";
                if (pdf || declaredPdf) {
                    extension = ".pdf";
                } else if (rar) {
                    extension = ".rar";
                } else if (path != null && path.matches(".*\\.[A-Za-z0-9]{1,10}$")) {
                    extension = path.substring(path.lastIndexOf('.'));
                }
                String filename = originalFilename(connection.getHeaderField("Content-Disposition"));
                if (filename == null) {
                    filename = "download-" + grant.deliveryId() + extension;
                } else if ((rar || pdf || declaredPdf)
                        && !filename.toLowerCase(Locale.ROOT).endsWith(extension)) {
                    if (filename.toLowerCase(Locale.ROOT).endsWith(".bin")) {
                        filename = filename.substring(0, filename.length() - 4);
                    }
                    filename += extension;
                }
                response.setHeader("Content-Disposition",
                        ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8)
                                .build().toString());
                response.setHeader("Cache-Control", "no-store, private");
                response.setHeader("Pragma", "no-cache");
                response.setHeader("X-Content-Type-Options", "nosniff");
                if (length >= 0) response.setContentLengthLong(length);
                byte[] buffer = new byte[16384];
                long transferred = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    transferred += count;
                    if (transferred > maxBytes)
                        throw new IOException("Archivo supera el limite permitido");
                    response.getOutputStream().write(buffer, 0, count);
                }
                if (length >= 0 && transferred != length)
                    throw new IOException("Descarga incompleta");
            }
        } catch (IOException exception) {
            if (response.isCommitted()) throw exception;
            response.reset();
            throw unavailable();
        } finally {
            connection.disconnect();
        }
    }

    private boolean startsWith(byte[] signature, byte[] prefix) {
        return signature.length >= prefix.length
                && Arrays.equals(signature, 0, prefix.length, prefix, 0, prefix.length);
    }

    private String originalFilename(String disposition) {
        if (disposition == null) return null;
        try {
            String filename = ContentDisposition.parse(disposition).getFilename();
            if (filename == null) return null;
            filename = filename.replace('\\', '/');
            filename = filename.substring(filename.lastIndexOf('/') + 1)
                    .replaceAll("[\\p{Cntrl}<>:\"|?*]", "_").strip();
            return filename.isEmpty() || filename.equals(".") || filename.equals("..")
                    || filename.length() > 200 ? null : filename;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private ExternalServiceException unavailable() {
        return new ExternalServiceException(
                "La descarga no esta disponible. Contacte a soporte si el problema persiste");
    }

    protected HttpURLConnection openConnection(URI source) throws IOException {
        return (HttpURLConnection) source.toURL().openConnection();
    }
}
