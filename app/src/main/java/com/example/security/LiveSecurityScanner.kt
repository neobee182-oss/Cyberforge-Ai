package com.example.security

import com.example.data.DnsAnalysis
import com.example.data.FindingCategory
import com.example.data.FindingSeverity
import com.example.data.HeaderCheck
import com.example.data.LiveScanResult
import com.example.data.RiskLevel
import com.example.data.SecurityFinding
import com.example.data.TlsAnalysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

class LiveSecurityScanner {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(SsrfGuard.ssrfSafeDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private val dohClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun scanWebsite(
        rawUrl: String,
        onStageUpdate: (String) -> Unit = {}
    ): LiveScanResult = withContext(Dispatchers.IO) {
        onStageUpdate("Validating URL & SSRF boundaries...")
        val validated = SsrfGuard.validateAndResolve(rawUrl)

        onStageUpdate("Checking HTTP -> HTTPS redirect & TLS handshake...")
        val redirectsHttp = checkHttpToHttpsRedirect(validated.host)

        onStageUpdate("Connecting to ${validated.host} & inspecting headers...")
        val fetchStart = System.currentTimeMillis()
        val fetchOutcome = fetchWithSafeRedirects("https://${validated.host}${extractPathAndQuery(validated.normalizedUrl)}")
            ?: fetchWithSafeRedirects(validated.normalizedUrl)
            ?: throw IllegalStateException("Target did not return an HTTP response.")
        val elapsedMs = (System.currentTimeMillis() - fetchStart).coerceAtLeast(1L)

        onStageUpdate("Analyzing TLS certificate & cipher suite...")
        val tlsAnalysis = buildTlsAnalysis(fetchOutcome, redirectsHttp)

        onStageUpdate("Auditing HTTP security headers...")
        val headerChecks = analyzeHeaders(fetchOutcome.headers, tlsAnalysis.httpsSupported)
        val headerScore = computeHeaderScore(headerChecks)

        onStageUpdate("Querying live DNS records (A, AAAA, MX, NS, TXT, DMARC, CAA)...")
        val dnsAnalysis = analyzeDns(validated.host)

        onStageUpdate("Calculating real risk score & findings...")
        val findings = buildFindings(
            hostname = validated.host,
            tls = tlsAnalysis,
            headerChecks = headerChecks,
            rawHeaders = fetchOutcome.headers,
            dns = dnsAnalysis
        )

        val riskScore = ((tlsAnalysis.score * 0.35) + (headerScore * 0.40) + (dnsAnalysis.score * 0.25))
            .toInt()
            .coerceIn(0, 100)
        val riskLevel = RiskLevel.fromScore(riskScore)

        val criticalOrHigh = findings.count {
            it.severity == FindingSeverity.CRITICAL || it.severity == FindingSeverity.HIGH
        }
        val issueCount = findings.count { it.severity != FindingSeverity.PASS }

        val summary = buildString {
            append("${validated.host} scored $riskScore/100 (${riskLevel.label}). ")
            append("TLS ${tlsAnalysis.grade} (${tlsAnalysis.tlsVersion}), ")
            append("Headers $headerScore/100, DNS ${dnsAnalysis.score}/100. ")
            if (criticalOrHigh > 0) {
                append("$criticalOrHigh critical/high issue(s) detected out of $issueCount finding(s).")
            } else if (issueCount > 0) {
                append("$issueCount hardening recommendation(s) identified.")
            } else {
                append("Strong posture across TLS, headers, and DNS.")
            }
        }

        LiveScanResult(
            targetUrl = validated.normalizedUrl,
            finalUrl = fetchOutcome.finalUrl,
            hostname = validated.host,
            resolvedIps = validated.resolvedIps,
            httpStatusCode = fetchOutcome.statusCode,
            responseTimeMs = elapsedMs,
            scannedAtUtc = formatUtcNow(),
            riskScore = riskScore,
            riskLevel = riskLevel,
            tls = tlsAnalysis,
            headers = headerChecks,
            headerScore = headerScore,
            dns = dnsAnalysis,
            findings = findings,
            summary = summary
        )
    }

    private data class FetchOutcome(
        val finalUrl: String,
        val statusCode: Int,
        val headers: Map<String, List<String>>,
        val isHttps: Boolean,
        val tlsVersion: String,
        val cipherSuite: String,
        val certificates: List<X509Certificate>,
        val tlsError: String?
    )

    private fun checkHttpToHttpsRedirect(host: String): Boolean {
        return try {
            val req = Request.Builder()
                .url("http://$host/")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val location = resp.header("Location").orEmpty()
                resp.code in 300..399 && location.lowercase().startsWith("https://")
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchWithSafeRedirects(startUrl: String): FetchOutcome? {
        var currentUrl = startUrl
        var hops = 0
        var lastOutcome: FetchOutcome? = null

        while (hops <= 3) {
            val validatedHop = SsrfGuard.validateAndResolve(currentUrl)
            val req = Request.Builder()
                .url(validatedHop.normalizedUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    // Read a tiny cap or close immediately so large bodies don't stall
                    resp.body?.close()

                    val handshake = resp.handshake
                    val certs = handshake?.peerCertificates?.filterIsInstance<X509Certificate>() ?: emptyList()
                    val headerMap = mutableMapOf<String, List<String>>()
                    for (name in resp.headers.names()) {
                        headerMap[name.lowercase()] = resp.headers.values(name)
                    }

                    lastOutcome = FetchOutcome(
                        finalUrl = validatedHop.normalizedUrl,
                        statusCode = resp.code,
                        headers = headerMap,
                        isHttps = validatedHop.scheme == "https",
                        tlsVersion = handshake?.tlsVersion?.javaName ?: if (validatedHop.scheme == "https") "Unknown" else "None",
                        cipherSuite = handshake?.cipherSuite?.javaName ?: "None",
                        certificates = certs,
                        tlsError = null
                    )

                    val location = resp.header("Location")
                    if (resp.code in 300..399 && !location.isNullOrBlank()) {
                        val nextUri = java.net.URI(validatedHop.normalizedUrl).resolve(location).toString()
                        currentUrl = nextUri
                        hops++
                    } else {
                        return lastOutcome
                    }
                }
            } catch (e: SSLHandshakeException) {
                if (startUrl.startsWith("https://")) {
                    return FetchOutcome(
                        finalUrl = validatedHop.normalizedUrl,
                        statusCode = 0,
                        headers = emptyMap(),
                        isHttps = false,
                        tlsVersion = "Handshake Failed",
                        cipherSuite = "None",
                        certificates = emptyList(),
                        tlsError = e.message ?: "TLS handshake or certificate verification failed."
                    )
                }
                throw e
            } catch (e: SocketTimeoutException) {
                if (lastOutcome != null) return lastOutcome
                throw IllegalStateException("Connection to ${validatedHop.host} timed out after strict limit.")
            }
        }
        return lastOutcome
    }

    private fun buildTlsAnalysis(outcome: FetchOutcome, redirectsHttpToHttps: Boolean): TlsAnalysis {
        if (!outcome.isHttps || outcome.certificates.isEmpty()) {
            return TlsAnalysis(
                httpsSupported = false,
                redirectsHttpToHttps = redirectsHttpToHttps,
                tlsVersion = outcome.tlsVersion,
                cipherSuite = outcome.cipherSuite,
                subject = "Unavailable",
                issuer = outcome.tlsError ?: "No TLS certificate presented",
                validFrom = "-",
                validUntil = "-",
                daysUntilExpiry = 0L,
                sanCount = 0,
                chainLength = 0,
                grade = "F",
                score = 10
            )
        }

        val leaf = outcome.certificates.first()
        val nowMs = System.currentTimeMillis()
        val daysRemaining = ((leaf.notAfter.time - nowMs) / (1000L * 60L * 60L * 24L))
        val sanCount = try {
            leaf.subjectAlternativeNames?.size ?: 0
        } catch (_: Exception) {
            0
        }

        var score = 100
        if (outcome.tlsVersion == "TLSv1.2") score -= 8
        else if (outcome.tlsVersion != "TLSv1.3") score -= 35

        if (!redirectsHttpToHttps) score -= 10
        if (daysRemaining < 0) score = 5
        else if (daysRemaining < 14) score -= 25
        else if (daysRemaining < 30) score -= 10

        val weakCipherKeywords = listOf("RC4", "DES", "3DES", "MD5", "NULL", "EXPORT", "ANON")
        if (weakCipherKeywords.any { outcome.cipherSuite.uppercase().contains(it) }) {
            score -= 35
        }
        score = score.coerceIn(0, 100)

        val grade = when {
            daysRemaining < 0 -> "F"
            score >= 95 -> "A+"
            score >= 85 -> "A"
            score >= 70 -> "B"
            score >= 50 -> "C"
            else -> "F"
        }

        val df = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        return TlsAnalysis(
            httpsSupported = true,
            redirectsHttpToHttps = redirectsHttpToHttps,
            tlsVersion = outcome.tlsVersion,
            cipherSuite = outcome.cipherSuite,
            subject = extractCn(leaf.subjectX500Principal.name),
            issuer = extractCn(leaf.issuerX500Principal.name),
            validFrom = df.format(leaf.notBefore),
            validUntil = df.format(leaf.notAfter),
            daysUntilExpiry = daysRemaining,
            sanCount = sanCount,
            chainLength = outcome.certificates.size,
            grade = grade,
            score = score
        )
    }

    private fun analyzeHeaders(headers: Map<String, List<String>>, isHttps: Boolean): List<HeaderCheck> {
        val checks = mutableListOf<HeaderCheck>()

        // 1. Strict-Transport-Security
        val hsts = headers["strict-transport-security"]?.firstOrNull()
        checks += if (hsts == null) {
            HeaderCheck(
                headerName = "Strict-Transport-Security",
                present = false,
                rawValue = null,
                severity = if (isHttps) FindingSeverity.HIGH else FindingSeverity.CRITICAL,
                assessment = "Missing HSTS header. Browsers may allow downgrade or initial HTTP requests.",
                recommendation = "Add: Strict-Transport-Security: max-age=31536000; includeSubDomains; preload"
            )
        } else {
            val maxAge = Regex("max-age=(\\d+)", RegexOption.IGNORE_CASE)
                .find(hsts)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            if (maxAge < 15_768_000L) {
                HeaderCheck(
                    headerName = "Strict-Transport-Security",
                    present = true,
                    rawValue = hsts,
                    severity = FindingSeverity.MEDIUM,
                    assessment = "HSTS present but max-age ($maxAge s) is under 6 months.",
                    recommendation = "Increase max-age to at least 31536000 (1 year)."
                )
            } else {
                HeaderCheck(
                    headerName = "Strict-Transport-Security",
                    present = true,
                    rawValue = hsts,
                    severity = FindingSeverity.PASS,
                    assessment = "Strong HSTS policy enforced (max-age=$maxAge s).",
                    recommendation = "Keep HSTS active; consider preload list submission."
                )
            }
        }

        // 2. Content-Security-Policy
        val csp = headers["content-security-policy"]?.firstOrNull()
        checks += if (csp == null) {
            HeaderCheck(
                headerName = "Content-Security-Policy",
                present = false,
                rawValue = null,
                severity = FindingSeverity.HIGH,
                assessment = "No CSP header detected. Increases exposure to XSS and script injection.",
                recommendation = "Define a strict CSP starting with default-src 'self'; object-src 'none'; frame-ancestors 'self';"
            )
        } else {
            val hasUnsafe = csp.contains("'unsafe-inline'") || csp.contains("'unsafe-eval'")
            HeaderCheck(
                headerName = "Content-Security-Policy",
                present = true,
                rawValue = csp.take(180),
                severity = if (hasUnsafe) FindingSeverity.MEDIUM else FindingSeverity.PASS,
                assessment = if (hasUnsafe) {
                    "CSP is present but permits 'unsafe-inline' or 'unsafe-eval'."
                } else {
                    "Content-Security-Policy is enforced without unsafe script directives."
                },
                recommendation = if (hasUnsafe) {
                    "Replace 'unsafe-inline'/'unsafe-eval' with cryptographic nonces or hashes."
                } else {
                    "Maintain strict CSP directives and monitor via report-uri / Reporting API."
                }
            )
        }

        // 3. X-Frame-Options (or CSP frame-ancestors)
        val xfo = headers["x-frame-options"]?.firstOrNull()
        val hasFrameAncestors = csp?.contains("frame-ancestors", ignoreCase = true) == true
        checks += if (xfo == null && !hasFrameAncestors) {
            HeaderCheck(
                headerName = "X-Frame-Options",
                present = false,
                rawValue = null,
                severity = FindingSeverity.MEDIUM,
                assessment = "Missing clickjacking defense (no X-Frame-Options or CSP frame-ancestors).",
                recommendation = "Set X-Frame-Options: DENY (or SAMEORIGIN) and CSP frame-ancestors 'self'."
            )
        } else {
            HeaderCheck(
                headerName = "X-Frame-Options",
                present = true,
                rawValue = xfo ?: "Covered via CSP frame-ancestors",
                severity = FindingSeverity.PASS,
                assessment = "Clickjacking protection configured.",
                recommendation = "Keep DENY/SAMEORIGIN or CSP frame-ancestors enforced."
            )
        }

        // 4. X-Content-Type-Options
        val xcto = headers["x-content-type-options"]?.firstOrNull()
        checks += if (xcto == null || !xcto.equals("nosniff", ignoreCase = true)) {
            HeaderCheck(
                headerName = "X-Content-Type-Options",
                present = xcto != null,
                rawValue = xcto,
                severity = FindingSeverity.MEDIUM,
                assessment = "Missing 'nosniff'. Browsers could MIME-sniff responses into executable content.",
                recommendation = "Add: X-Content-Type-Options: nosniff"
            )
        } else {
            HeaderCheck(
                headerName = "X-Content-Type-Options",
                present = true,
                rawValue = xcto,
                severity = FindingSeverity.PASS,
                assessment = "MIME-type sniffing disabled (nosniff).",
                recommendation = "Configuration is optimal."
            )
        }

        // 5. Referrer-Policy
        val refPol = headers["referrer-policy"]?.firstOrNull()
        checks += if (refPol == null) {
            HeaderCheck(
                headerName = "Referrer-Policy",
                present = false,
                rawValue = null,
                severity = FindingSeverity.LOW,
                assessment = "Missing Referrer-Policy. Full URL paths/query tokens could leak to third parties.",
                recommendation = "Set Referrer-Policy: strict-origin-when-cross-origin"
            )
        } else {
            HeaderCheck(
                headerName = "Referrer-Policy",
                present = true,
                rawValue = refPol,
                severity = FindingSeverity.PASS,
                assessment = "Referrer leakage policy explicitly configured ($refPol).",
                recommendation = "Keep strict-origin-when-cross-origin or no-referrer."
            )
        }

        // 6. Permissions-Policy
        val permPol = headers["permissions-policy"]?.firstOrNull()
        checks += if (permPol == null) {
            HeaderCheck(
                headerName = "Permissions-Policy",
                present = false,
                rawValue = null,
                severity = FindingSeverity.LOW,
                assessment = "Missing Permissions-Policy. Browser features (camera, mic, geolocation) are unrestricted.",
                recommendation = "Set Permissions-Policy: camera=(), microphone=(), geolocation=()"
            )
        } else {
            HeaderCheck(
                headerName = "Permissions-Policy",
                present = true,
                rawValue = permPol.take(140),
                severity = FindingSeverity.PASS,
                assessment = "Browser feature permissions restricted.",
                recommendation = "Keep unused browser APIs disabled."
            )
        }

        // 7. Cross-Origin-Opener-Policy
        val coop = headers["cross-origin-opener-policy"]?.firstOrNull()
        checks += if (coop == null) {
            HeaderCheck(
                headerName = "Cross-Origin-Opener-Policy",
                present = false,
                rawValue = null,
                severity = FindingSeverity.LOW,
                assessment = "COOP header absent. Process isolation against Spectre/cross-window leaks is weaker.",
                recommendation = "Set Cross-Origin-Opener-Policy: same-origin"
            )
        } else {
            HeaderCheck(
                headerName = "Cross-Origin-Opener-Policy",
                present = true,
                rawValue = coop,
                severity = FindingSeverity.PASS,
                assessment = "Cross-Origin-Opener-Policy active ($coop).",
                recommendation = "Configuration is optimal."
            )
        }

        return checks
    }

    private fun computeHeaderScore(checks: List<HeaderCheck>): Int {
        var score = 100
        for (c in checks) {
            score -= when (c.severity) {
                FindingSeverity.CRITICAL -> 28
                FindingSeverity.HIGH -> 20
                FindingSeverity.MEDIUM -> 12
                FindingSeverity.LOW -> 5
                FindingSeverity.PASS -> 0
            }
        }
        return score.coerceIn(0, 100)
    }

    private fun analyzeDns(host: String): DnsAnalysis {
        val apex = extractApexDomain(host)
        val a = queryDoh(host, "A")
        val aaaa = queryDoh(host, "AAAA")
        val mx = queryDoh(apex, "MX")
        val ns = queryDoh(apex, "NS")
        val txt = queryDoh(apex, "TXT")
        val dmarcTxt = queryDoh("_dmarc.$apex", "TXT")
        val caa = queryDoh(apex, "CAA")

        val spf = txt.firstOrNull { it.contains("v=spf1", ignoreCase = true) }
        val dmarc = dmarcTxt.firstOrNull { it.contains("v=DMARC1", ignoreCase = true) }

        var score = 40
        if (a.isNotEmpty() || aaaa.isNotEmpty()) score += 10
        if (aaaa.isNotEmpty()) score += 10
        if (spf != null) score += 15
        if (dmarc != null) {
            score += if (dmarc.contains("p=reject", ignoreCase = true) || dmarc.contains("p=quarantine", ignoreCase = true)) 15 else 10
        }
        if (caa.isNotEmpty()) score += 10

        return DnsAnalysis(
            aRecords = a,
            aaaaRecords = aaaa,
            mxRecords = mx,
            nsRecords = ns,
            txtRecords = txt,
            caaRecords = caa,
            spfRecord = spf,
            dmarcRecord = dmarc,
            hasIpv6 = aaaa.isNotEmpty(),
            hasCaa = caa.isNotEmpty(),
            hasSpf = spf != null,
            hasDmarc = dmarc != null,
            score = score.coerceIn(0, 100)
        )
    }

    private fun queryDoh(name: String, type: String): List<String> {
        return try {
            val req = Request.Builder()
                .url("https://dns.google/resolve?name=${java.net.URLEncoder.encode(name, "UTF-8")}&type=$type")
                .header("Accept", "application/dns-json")
                .get()
                .build()
            dohClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val results = mutableListOf<String>()
                for (i in 0 until answers.length()) {
                    val obj = answers.optJSONObject(i) ?: continue
                    val data = obj.optString("data").trim().trim('"')
                    if (data.isNotEmpty()) results.add(data)
                }
                results
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun buildFindings(
        hostname: String,
        tls: TlsAnalysis,
        headerChecks: List<HeaderCheck>,
        rawHeaders: Map<String, List<String>>,
        dns: DnsAnalysis
    ): List<SecurityFinding> {
        val findings = mutableListOf<SecurityFinding>()

        if (!tls.httpsSupported) {
            findings += SecurityFinding(
                id = "tls_missing",
                title = "HTTPS / Valid TLS Unavailable",
                category = FindingCategory.TLS,
                severity = FindingSeverity.CRITICAL,
                evidence = tls.issuer,
                explanation = "Connections to $hostname failed TLS verification or used unencrypted HTTP.",
                remediation = "Provision a valid TLS certificate (e.g., Let's Encrypt / Cloudflare Universal SSL) and disable plaintext HTTP."
            )
        } else {
            if (tls.daysUntilExpiry < 0) {
                findings += SecurityFinding(
                    id = "tls_expired",
                    title = "TLS Certificate Expired",
                    category = FindingCategory.TLS,
                    severity = FindingSeverity.CRITICAL,
                    evidence = "Expired on ${tls.validUntil}",
                    explanation = "Browsers reject expired certificates and display full-page security warnings.",
                    remediation = "Renew the certificate immediately and enable automated ACME/Certbot renewal."
                )
            } else if (tls.daysUntilExpiry < 21) {
                findings += SecurityFinding(
                    id = "tls_expiring",
                    title = "TLS Certificate Expiring Soon (${tls.daysUntilExpiry}d)",
                    category = FindingCategory.TLS,
                    severity = FindingSeverity.MEDIUM,
                    evidence = "Expires ${tls.validUntil}",
                    explanation = "Short remaining validity risks unexpected outage if auto-renewal fails.",
                    remediation = "Verify ACME/CA auto-renewal cron or certificate manager."
                )
            } else {
                findings += SecurityFinding(
                    id = "tls_ok",
                    title = "Valid TLS Certificate (${tls.tlsVersion})",
                    category = FindingCategory.TLS,
                    severity = FindingSeverity.PASS,
                    evidence = "${tls.issuer} • ${tls.daysUntilExpiry} days remaining • ${tls.cipherSuite}",
                    explanation = "Encrypted transport is active using ${tls.tlsVersion}.",
                    remediation = "Continue automated certificate lifecycle management."
                )
            }

            if (!tls.redirectsHttpToHttps) {
                findings += SecurityFinding(
                    id = "http_redirect",
                    title = "HTTP Does Not Enforce HTTPS Redirect",
                    category = FindingCategory.NETWORK,
                    severity = FindingSeverity.MEDIUM,
                    evidence = "http://$hostname/ did not issue a 301/308 redirect to https://",
                    explanation = "Users typing the domain without https:// may initially connect over unencrypted HTTP.",
                    remediation = "Configure a permanent 301/308 redirect from port 80 to https://$hostname/."
                )
            }
        }

        // Header findings
        headerChecks.forEachIndexed { idx, hc ->
            findings += SecurityFinding(
                id = "hdr_$idx",
                title = if (hc.present && hc.severity == FindingSeverity.PASS) {
                    "${hc.headerName} Enforced"
                } else if (hc.present) {
                    "Weak ${hc.headerName}"
                } else {
                    "Missing ${hc.headerName}"
                },
                category = FindingCategory.HEADERS,
                severity = hc.severity,
                evidence = hc.rawValue ?: "Header absent in HTTP response",
                explanation = hc.assessment,
                remediation = hc.recommendation
            )
        }

        // Server / X-Powered-By Fingerprinting check
        val serverBanner = rawHeaders["server"]?.firstOrNull()
        val poweredBy = rawHeaders["x-powered-by"]?.firstOrNull()
        if (!poweredBy.isNullOrBlank() || (serverBanner != null && serverBanner.any { it.isDigit() })) {
            findings += SecurityFinding(
                id = "info_leak",
                title = "Technology Stack Fingerprinting Leak",
                category = FindingCategory.HEADERS,
                severity = FindingSeverity.LOW,
                evidence = listOfNotNull(
                    serverBanner?.let { "Server: $it" },
                    poweredBy?.let { "X-Powered-By: $it" }
                ).joinToString(" | "),
                explanation = "Exposing exact server or framework versions helps attackers match known CVEs.",
                remediation = "Strip X-Powered-By and minimize Server version tokens (e.g., Nginx server_tokens off;)."
            )
        }

        // DNS Findings
        if (!dns.hasSpf) {
            findings += SecurityFinding(
                id = "dns_spf",
                title = "Missing SPF Record",
                category = FindingCategory.DNS,
                severity = FindingSeverity.MEDIUM,
                evidence = "No v=spf1 TXT record found on domain",
                explanation = "Without SPF, attackers can more easily spoof emails claiming to originate from this domain.",
                remediation = "Publish a TXT record: v=spf1 include:_spf.yourprovider.com -all"
            )
        } else {
            findings += SecurityFinding(
                id = "dns_spf_ok",
                title = "SPF Record Configured",
                category = FindingCategory.DNS,
                severity = FindingSeverity.PASS,
                evidence = dns.spfRecord ?: "SPF active",
                explanation = "Sender Policy Framework restricts authorized mail servers.",
                remediation = "Verify -all or ~all qualifier matches authorized mail senders."
            )
        }

        if (!dns.hasDmarc) {
            findings += SecurityFinding(
                id = "dns_dmarc",
                title = "Missing DMARC Policy",
                category = FindingCategory.DNS,
                severity = FindingSeverity.MEDIUM,
                evidence = "No v=DMARC1 record at _dmarc.$hostname",
                explanation = "Missing DMARC weakens protection against domain spoofing and phishing.",
                remediation = "Add TXT record at _dmarc: v=DMARC1; p=quarantine; rua=mailto:dmarc@yourdomain"
            )
        } else {
            findings += SecurityFinding(
                id = "dns_dmarc_ok",
                title = "DMARC Policy Present",
                category = FindingCategory.DNS,
                severity = FindingSeverity.PASS,
                evidence = dns.dmarcRecord ?: "DMARC active",
                explanation = "Receiving mail servers can validate alignment and enforce policy.",
                remediation = "Progress from p=none to p=quarantine or p=reject once reports are clean."
            )
        }

        if (!dns.hasCaa) {
            findings += SecurityFinding(
                id = "dns_caa",
                title = "No DNS CAA Record",
                category = FindingCategory.DNS,
                severity = FindingSeverity.LOW,
                evidence = "No CAA record restricting Certificate Authorities",
                explanation = "Any public CA could theoretically issue a certificate for this domain if validation is bypassed.",
                remediation = "Publish a CAA record, e.g. 0 issue \"letsencrypt.org\"."
            )
        }

        return findings.sortedByDescending { it.severity.weight }
    }

    private fun extractPathAndQuery(normalizedUrl: String): String {
        return try {
            val uri = java.net.URI(normalizedUrl)
            val path = if (uri.rawPath.isNullOrEmpty()) "/" else uri.rawPath
            val query = if (uri.rawQuery.isNullOrEmpty()) "" else "?${uri.rawQuery}"
            "$path$query"
        } catch (_: Exception) {
            "/"
        }
    }

    private fun extractCn(dn: String): String {
        val cnMatch = Regex("CN=([^,]+)").find(dn)
        return cnMatch?.groupValues?.getOrNull(1)?.trim() ?: dn.take(60)
    }

    private fun extractApexDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts[parts.size - 1]}" else host
    }

    private fun formatUtcNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    companion object {
        private const val USER_AGENT = "CyberForgeAI-SecurityScanner/1.0 (+Android)"
    }
}
