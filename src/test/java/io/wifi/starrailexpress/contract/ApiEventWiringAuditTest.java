// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ensures every {@code Event} declared under {@code src/api/java} is either directly invoked
 * by StarRailExpress ({@code src/main/java}) or explicitly documented as bridged by {@code habitrain_core}.
 */
class ApiEventWiringAuditTest {
    private static final Pattern EVENT_DECL = Pattern.compile(
            "public\\s+static\\s+final\\s+Event<[^>]+>\\s+([A-Z0-9_]+)\\s*=");

    // Events intentionally invoked by optional habitrain_core adapters and documented as such.
    private static final Set<String> DOCUMENTED_EXTERNAL_BRIDGES = Set.of(
            "ClientWeaponEffectEvents.SOUND",
            "RoleBehaviorEvents.AFTER_REVIVAL"
    );

    @Test
    void everyDeclaredApiEventIsWiredOrDocumentedAsExternalBridge() throws Exception {
        Path apiDir = Path.of("src/api/java");
        Path mainDir = Path.of("src/main/java");
        assertTrue(Files.isDirectory(apiDir), "Missing src/api/java");
        assertTrue(Files.isDirectory(mainDir), "Missing src/main/java");

        StringBuilder mainCorpusBuilder = new StringBuilder();
        try (var stream = Files.walk(mainDir)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                mainCorpusBuilder.append(Files.readString(file)).append('\n');
            }
        }
        String mainCorpus = mainCorpusBuilder.toString();

        List<String> unwired = new ArrayList<>();
        List<String> undocumentedBridges = new ArrayList<>();
        try (var stream = Files.walk(apiDir)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String source = Files.readString(file);
                String className = file.getFileName().toString().replace(".java", "");
                var matcher = EVENT_DECL.matcher(source);
                while (matcher.find()) {
                    String eventName = matcher.group(1);
                    String qualified = className + "." + eventName;
                    Pattern invokePattern = Pattern.compile(
                            "\\b" + Pattern.quote(eventName) + "\\s*\\.\\s*invoker\\s*\\(");
                    boolean invokedInSre = invokePattern.matcher(mainCorpus).find();
                    if (DOCUMENTED_EXTERNAL_BRIDGES.contains(qualified)) {
                        if (!source.contains("habitrain_core")) {
                            undocumentedBridges.add(qualified + " must document its habitrain_core bridge in Javadoc");
                        }
                        continue;
                    }
                    if (!invokedInSre) {
                        unwired.add(qualified);
                    }
                }
            }
        }

        assertTrue(unwired.isEmpty(),
                "Declared API event(s) have no invoker in SRE src/main/java: " + unwired);
        assertTrue(undocumentedBridges.isEmpty(),
                "External-bridge API event(s) missing Javadoc notice: " + undocumentedBridges);
    }
}
