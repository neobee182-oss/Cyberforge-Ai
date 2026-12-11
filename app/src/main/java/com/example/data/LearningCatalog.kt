package com.example.data

object LearningCatalog {
    val modules: List<LearningModule> = listOf(
        LearningModule(
            id = "tls_pki",
            title = "TLS 1.3 & Certificate Lifecycle",
            category = "Transport Security",
            difficulty = "Core",
            readTimeMinutes = 4,
            summary = "Understand how TLS 1.3 eliminates legacy handshake round-trips, drops weak RSA/CBC ciphers, and why HSTS prevents SSL-stripping downgrade attacks.",
            keyTakeaways = listOf(
                "Prefer TLS 1.3 (AEAD ciphers like AES-GCM & ChaCha20-Poly1305) and disable TLS 1.0/1.1.",
                "Automate certificate renewal before 30 days remaining to avoid sudden browser hard-blocks.",
                "Pair HTTPS redirects (301/308) with Strict-Transport-Security max-age >= 31536000."
            ),
            remediationSnippet = """
                # Nginx Modern TLS & HSTS
                ssl_protocols TLSv1.2 TLSv1.3;
                ssl_prefer_server_ciphers off;
                add_header Strict-Transport-Security "max-age=31536000; includeSubDomains; preload" always;
            """.trimIndent(),
            quizQuestion = "Why does HTTPS alone still leave first-time HTTP visitors vulnerable without HSTS?",
            quizOptions = listOf(
                "TLS 1.3 encrypts only POST requests",
                "An active attacker can intercept the initial plain HTTP redirect (SSL stripping)",
                "Browsers cache HTTP 200 responses forever"
            ),
            correctOptionIndex = 1,
            quizExplanation = "Without HSTS (Strict-Transport-Security), a user typing domain.com initially connects on port 80 where a MitM attacker can strip the HTTPS redirect."
        ),
        LearningModule(
            id = "http_headers",
            title = "HTTP Security Headers Mastery",
            category = "AppSec",
            difficulty = "Intermediate",
            readTimeMinutes = 5,
            summary = "Browser-enforced defense-in-depth headers stop XSS execution, clickjacking overlays, MIME confusion, and sensitive referrer leaks.",
            keyTakeaways = listOf(
                "Content-Security-Policy (CSP) restricts script origins and mitigates Cross-Site Scripting (XSS).",
                "X-Content-Type-Options: nosniff blocks browsers from guessing executable MIME types.",
                "X-Frame-Options: DENY or CSP frame-ancestors prevents clickjacking UI redressing.",
                "Permissions-Policy disables unused hardware APIs like camera, microphone, and geolocation."
            ),
            remediationSnippet = """
                add_header Content-Security-Policy "default-src 'self'; object-src 'none'; frame-ancestors 'none';" always;
                add_header X-Content-Type-Options "nosniff" always;
                add_header Referrer-Policy "strict-origin-when-cross-origin" always;
                add_header Permissions-Policy "camera=(), microphone=(), geolocation=()" always;
            """.trimIndent(),
            quizQuestion = "Which CSP keyword significantly weakens XSS protection when present in script-src?",
            quizOptions = listOf(
                "'self'",
                "'unsafe-inline'",
                "https:"
            ),
            correctOptionIndex = 1,
            quizExplanation = "'unsafe-inline' allows arbitrary inline <script> tags and event handlers to execute, neutralizing the primary XSS defense of CSP."
        ),
        LearningModule(
            id = "dns_email",
            title = "DNS Security: SPF, DMARC & CAA",
            category = "Infrastructure",
            difficulty = "Core",
            readTimeMinutes = 4,
            summary = "DNS records govern who can send email on behalf of your domain and which Certificate Authorities are allowed to mint TLS certificates.",
            keyTakeaways = listOf(
                "SPF (v=spf1) lists authorized sending mail IPs/servers and ends with -all or ~all.",
                "DMARC (_dmarc TXT) aligns SPF/DKIM and enforces p=quarantine or p=reject against spoofing.",
                "CAA records restrict which Certificate Authorities (e.g., letsencrypt.org) may issue TLS certs."
            ),
            remediationSnippet = """
                @     TXT "v=spf1 include:_spf.google.com -all"
                _dmarc TXT "v=DMARC1; p=reject; rua=mailto:dmarc@example.com"
                @     CAA 0 issue "letsencrypt.org"
            """.trimIndent(),
            quizQuestion = "What does a DNS CAA record protect your domain against?",
            quizOptions = listOf(
                "DDoS amplification attacks",
                "Unauthorized Certificate Authorities issuing TLS certificates for your domain",
                "SQL injection on login endpoints"
            ),
            correctOptionIndex = 1,
            quizExplanation = "Certification Authority Authorization (CAA) tells public CAs which specific authorities are permitted to issue certificates for your domain."
        ),
        LearningModule(
            id = "ssrf_defense",
            title = "SSRF & Internal Network Isolation",
            category = "Cloud Security",
            difficulty = "Advanced",
            readTimeMinutes = 5,
            summary = "Server-Side Request Forgery tricks scanners or URL fetchers into probing localhost, RFC1918 subnets, or cloud metadata endpoints (169.254.169.254).",
            keyTakeaways = listOf(
                "Validate scheme (http/https only) and block embedded URL credentials and internal hostnames.",
                "Resolve DNS at socket connection time and reject loopback, private, link-local, and CGNAT IPs.",
                "Re-validate every HTTP redirect hop to stop open-redirect or DNS-rebinding bypasses."
            ),
            remediationSnippet = """
                // Defense-in-depth at socket DNS resolution:
                if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress) {
                    throw SecurityException("Blocked internal network IP")
                }
            """.trimIndent(),
            quizQuestion = "Why must a security scanner validate resolved IP addresses again during HTTP redirects and socket connection?",
            quizOptions = listOf(
                "To speed up TLS handshakes",
                "To prevent DNS rebinding and redirect-based SSRF to internal IPs like 169.254.169.254",
                "To bypass CORS restrictions"
            ),
            correctOptionIndex = 1,
            quizExplanation = "An attacker can pass initial URL validation with a public domain that returns a 302 redirect to http://169.254.169.254/ or uses short-TTL DNS rebinding."
        )
    )
}
