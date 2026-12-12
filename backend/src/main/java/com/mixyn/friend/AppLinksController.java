package com.mixyn.friend;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Android App Links: the phone asks the server which app may open its invitation links (/i/CODE) straight
 * away, and matches the answer against the certificate the installed app is signed with. Open to anyone.
 */
@RestController
public class AppLinksController {

    private final String certificate;

    public AppLinksController(@Value("${mixyn.app-cert-sha256}") String certificate) {
        this.certificate = certificate;
    }

    @GetMapping("/.well-known/assetlinks.json")
    public List<Map<String, Object>> assetLinks() {
        return List.of(Map.of(
                "relation", List.of("delegate_permission/common.handle_all_urls"),
                "target", Map.of(
                        "namespace", "android_app",
                        "package_name", "com.mixyn.app",
                        "sha256_cert_fingerprints", List.of(certificate))));
    }
}
