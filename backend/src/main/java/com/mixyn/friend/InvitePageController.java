package com.mixyn.friend;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Where an invitation link leads: a small page with a button that opens the app on the invitation
 * (mixyn://invite/CODE). Open to anyone, so it says nothing about who the code belongs to.
 */
@RestController
public class InvitePageController {

    private static final String PAGE = """
            <!doctype html>
            <html lang="en">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Join me on Mixyn</title>
            <style>
            body{margin:0;padding:64px 24px;font-family:system-ui,sans-serif;color:#1C1A17;text-align:center}
            h1{font-family:Georgia,serif;font-weight:400;font-size:40px;margin:0 0 12px}
            p{color:#77746E;line-height:1.5;max-width:320px;margin:0 auto 28px}
            a{display:inline-block;padding:16px 32px;border-radius:999px;background:#5B5A2C;color:#fff;
              font-weight:600;text-decoration:none}
            </style>
            </head>
            <body>
            <h1>Mixyn</h1>
            <p>A friend invited you. With Mixyn installed on this Android phone, tap the button and you
            will be friends right away.</p>
            <a href="mixyn://invite/%s">Open in Mixyn</a>
            <p style="margin-top:28px">No app yet? Ask your friend for it, install it, then open this link again.</p>
            </body>
            </html>
            """;

    @GetMapping("/i/{code}")
    public ResponseEntity<String> invite(@PathVariable String code) {
        // The code goes into the page, so nothing but a code gets there.
        if (!code.matches("[A-Za-z0-9-]{1,32}")) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
                .body(PAGE.formatted(FriendService.normalizeCode(code)));
    }
}
