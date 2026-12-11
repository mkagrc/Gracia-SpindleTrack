package com.spindletrack;

import com.spindletrack.security.FirebaseTokenVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.firebase.FirebaseApp;
import org.junit.jupiter.api.Test;

/**
 * Tests must run against mocks, never the real Firebase project.
 * This guard fails when the test JVM has initialized the Firebase SDK or when
 * test sources/resources start wiring real credentials.
 */
class TestCredentialIsolationGuardTest {
    private static final String SELF = "TestCredentialIsolationGuardTest.java";
    private static final List<String> FORBIDDEN_SOURCE_TOKENS = List.of(
            "FirebaseApp.initializeApp",
            "FirebaseOptions.builder",
            "GoogleCredentials.fromStream",
            "GoogleCredentials.getApplicationDefault",
            "FirestoreClient.getFirestore",
            "FirebaseAuth.getInstance");
    private static final List<String> FORBIDDEN_CONFIG_TOKENS = List.of(
            "spindletrack.firebase.service-account-path",
            "FIREBASE_SERVICE_ACCOUNT_PATH",
            "firebase.service-account");

    @Test
    void noFirebaseAppHasBeenInitializedByTests() {
        assertEquals(List.of(), FirebaseApp.getApps(),
                "Tests initialized a real Firebase app. Mock FirebaseTokenVerifier and Firestore instead.");
    }

    @Test
    void testSourcesDoNotInitializeRealFirebaseClients() throws IOException {
        List<String> offenders = new ArrayList<>();
        scan(Path.of("src", "test", "java"), FORBIDDEN_SOURCE_TOKENS, offenders);
        assertTrue(offenders.isEmpty(),
                "Test sources must not initialize real Firebase/Firestore clients: " + offenders);
    }

    @Test
    void testResourcesDoNotConfigureRealFirebaseCredentials() throws IOException {
        List<String> offenders = new ArrayList<>();
        scan(Path.of("src", "test", "resources"), FORBIDDEN_CONFIG_TOKENS, offenders);
        assertTrue(offenders.isEmpty(),
                "Test resources must not configure real Firebase credentials: " + offenders);
    }

    private static void scan(Path root, List<String> tokens, List<String> offenders) throws IOException {
        Path directory = resolveDirectory(root);
        if (directory == null) return;
        try (Stream<Path> files = Files.walk(directory)) {
            files.filter(Files::isRegularFile)
                    .filter(file -> !SELF.equals(file.getFileName().toString()))
                    .forEach(file -> collectOffenders(file, tokens, offenders));
        }
    }

    private static Path resolveDirectory(Path root) {
        if (Files.isDirectory(root)) return root;
        Path nested = Path.of("backend").resolve(root);
        return Files.isDirectory(nested) ? nested : null;
    }

    private static void collectOffenders(Path file, List<String> tokens, List<String> offenders) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            offenders.add(file + " (unreadable: " + exception.getMessage() + ")");
            return;
        }
        for (int index = 0; index < lines.size(); index++) {
            for (String token : tokens) {
                if (lines.get(index).contains(token)) {
                    offenders.add(file + ":" + (index + 1) + " -> " + token);
                }
            }
        }
    }
}
