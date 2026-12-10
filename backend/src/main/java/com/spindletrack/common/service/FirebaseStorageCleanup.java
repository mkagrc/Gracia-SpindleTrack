package com.spindletrack.common.service;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Deletes the user's fixed profile-picture object through the Firebase Storage
 * REST API because the Admin SDK has no Storage module.
 */
@Component
public class FirebaseStorageCleanup {
    private final FirebaseAdminTokenVerifier firebase;
    private final String bucket;
    private final HttpClient httpClient;

    public FirebaseStorageCleanup(FirebaseAdminTokenVerifier firebase,
            @Value("${spindletrack.firebase.storage-bucket:}") String bucket) {
        this.firebase = firebase;
        this.bucket = bucket == null ? "" : bucket.trim();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public void deleteProfilePhoto(String uid) {
        if (bucket.isBlank()) throw new IllegalStateException("Firebase Storage bucket is not configured.");
        if (uid == null || uid.isBlank()) return;
        String object = URLEncoder.encode("users/" + uid + "/profile-photo", StandardCharsets.UTF_8);
        URI uri = URI.create("https://firebasestorage.googleapis.com/v0/b/" + bucket + "/o/" + object);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + firebase.cloudAccessToken())
                .timeout(Duration.ofSeconds(10))
                .DELETE()
                .build();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status != 200 && status != 204 && status != 404) {
                throw new IllegalStateException("Storage delete failed with status " + status + ".");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Storage delete was interrupted.", exception);
        } catch (IOException exception) {
            throw new IllegalStateException("Storage delete failed.", exception);
        }
    }
}
