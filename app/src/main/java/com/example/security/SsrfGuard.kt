package com.example.security

import okhttp3.Dns
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

class SsrfBlockedException(message: String) : SecurityException(message)

data class ValidatedTarget(
    val normalizedUrl: String,
    val host: String,
    val port: Int,
    val scheme: String,
    val resolvedIps: List<String>
)

object SsrfGuard {

    private val BLOCKED_HOSTNAMES = setOf(
        "localhost",
        "localhost.localdomain",
        "ip6-localhost",
        "ip6-loopback",
        "metadata.google.internal",
        "metadata",
        "instance-data"
    )

    private val BLOCKED_SUFFIXES = listOf(
        ".local",
        ".internal",
        ".localhost",
        ".localdomain",
        ".home.arpa",
        ".corp",
        ".lan",
        ".intranet"
    )

    private val ALLOWED_PORTS = setOf(-1, 80, 443)

    /**
     * Validates a user-provided URL against SSRF, scheme abuse, embedded credentials,
     * restricted internal ports, and private/internal IP resolution.
     */
    fun validateAndResolve(rawInput: String): ValidatedTarget {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            throw SsrfBlockedException("Enter a domain or URL to scan (e.g., https://example.com).")
        }
        if (trimmed.length > 450) {
            throw SsrfBlockedException("URL exceeds maximum allowed length (450 characters).")
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            throw SsrfBlockedException("URL contains invalid whitespace or control characters.")
        }

        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val uri = try {
            URI(withScheme)
        } catch (e: Exception) {
            throw SsrfBlockedException("Malformed URL syntax: ${e.message ?: "invalid URI"}")
        }

        val scheme = uri.scheme?.lowercase()
            ?: throw SsrfBlockedException("Missing URL scheme. Use http:// or https://.")
        if (scheme != "http" && scheme != "https") {
            throw SsrfBlockedException("Blocked scheme '$scheme'. Only public http:// and https:// URLs are permitted.")
        }

        if (!uri.userInfo.isNullOrEmpty()) {
            throw SsrfBlockedException("Embedded URL credentials (user:pass@host) are blocked for security.")
        }

        val host = uri.host?.lowercase()?.trimEnd('.')
            ?: throw SsrfBlockedException("Unable to extract a valid hostname from the URL.")

        if (host in BLOCKED_HOSTNAMES || BLOCKED_SUFFIXES.any { host.endsWith(it) }) {
            throw SsrfBlockedException("SSRF Guard: '$host' is a restricted local or internal hostname.")
        }

        if (uri.port !in ALLOWED_PORTS) {
            throw SsrfBlockedException("Port ${uri.port} is blocked. Only standard web ports (80, 443) are permitted.")
        }

        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: UnknownHostException) {
            throw SsrfBlockedException("DNS resolution failed for '$host'. Verify the public domain exists.")
        }

        if (addresses.isEmpty()) {
            throw SsrfBlockedException("No public IP addresses resolved for '$host'.")
        }

        val publicIps = mutableListOf<String>()
        for (addr in addresses) {
            val blockReason = checkAddressBlockedReason(addr)
            if (blockReason != null) {
                throw SsrfBlockedException("SSRF Guard blocked '$host' -> ${addr.hostAddress} ($blockReason).")
            }
            addr.hostAddress?.let { publicIps.add(it) }
        }

        val normalizedPath = if (uri.rawPath.isNullOrEmpty()) "" else uri.rawPath
        val normalizedQuery = if (uri.rawQuery.isNullOrEmpty()) "" else "?${uri.rawQuery}"
        val normalizedUrl = "$scheme://$host$normalizedPath$normalizedQuery"

        return ValidatedTarget(
            normalizedUrl = normalizedUrl,
            host = host,
            port = if (uri.port != -1) uri.port else if (scheme == "https") 443 else 80,
            scheme = scheme,
            resolvedIps = publicIps.distinct()
        )
    }

    /**
     * OkHttp Dns implementation that re-checks every resolved InetAddress right at
     * connection time to prevent DNS rebinding (TOCTOU SSRF).
     */
    val ssrfSafeDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val cleanHost = hostname.lowercase().trimEnd('.')
            if (cleanHost in BLOCKED_HOSTNAMES || BLOCKED_SUFFIXES.any { cleanHost.endsWith(it) }) {
                throw UnknownHostException("SSRF Guard blocked restricted hostname: $hostname")
            }
            val resolved = Dns.SYSTEM.lookup(hostname)
            if (resolved.isEmpty()) {
                throw UnknownHostException("No addresses found for $hostname")
            }
            for (addr in resolved) {
                val reason = checkAddressBlockedReason(addr)
                if (reason != null) {
                    throw UnknownHostException("SSRF Guard blocked address ${addr.hostAddress}: $reason")
                }
            }
            return resolved
        }
    }

    fun checkAddressBlockedReason(address: InetAddress): String? {
        if (address.isAnyLocalAddress) return "Unspecified / 0.0.0.0 address"
        if (address.isLoopbackAddress) return "Loopback address"
        if (address.isLinkLocalAddress) return "Link-local / Cloud Metadata range"
        if (address.isSiteLocalAddress) return "Private RFC1918 / Site-local network"
        if (address.isMulticastAddress) return "Multicast address"

        val bytes = address.address
        if (address is Inet4Address && bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF

            // 0.0.0.0/8 ("this" network)
            if (b0 == 0) return "Reserved 0.0.0.0/8 block"
            // 10.0.0.0/8
            if (b0 == 10) return "Private 10.0.0.0/8 block"
            // 100.64.0.0/10 (Carrier-grade NAT / RFC 6598)
            if (b0 == 100 && b1 in 64..127) return "CGNAT 100.64.0.0/10 block"
            // 127.0.0.0/8
            if (b0 == 127) return "Loopback 127.0.0.0/8 block"
            // 169.254.0.0/16 (Link-local / AWS/GCP/Azure IMDS)
            if (b0 == 169 && b1 == 254) return "Cloud Metadata / Link-local 169.254.0.0/16"
            // 172.16.0.0/12
            if (b0 == 172 && b1 in 16..31) return "Private 172.16.0.0/12 block"
            // 192.0.0.0/24 (IETF Protocol Assignments)
            if (b0 == 192 && b1 == 0 && b2 == 0) return "Reserved 192.0.0.0/24 block"
            // 192.0.2.0/24 (TEST-NET-1)
            if (b0 == 192 && b1 == 0 && b2 == 2) return "Documentation TEST-NET-1 block"
            // 192.168.0.0/16
            if (b0 == 192 && b1 == 168) return "Private 192.168.0.0/16 block"
            // 198.18.0.0/15 (Benchmarking)
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return "Benchmarking 198.18.0.0/15 block"
            // 198.51.100.0/24 (TEST-NET-2)
            if (b0 == 198 && b1 == 51 && b2 == 100) return "Documentation TEST-NET-2 block"
            // 203.0.113.0/24 (TEST-NET-3)
            if (b0 == 203 && b1 == 0 && b2 == 113) return "Documentation TEST-NET-3 block"
            // 224.0.0.0/4 & 240.0.0.0/4 (Multicast & Reserved)
            if (b0 >= 224) return "Multicast/Reserved >=224.0.0.0 block"
        } else if (address is Inet6Address && bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // Unique Local Address fc00::/7
            if ((b0 and 0xFE) == 0xFC) return "IPv6 Unique Local Address (fc00::/7)"
            // Link-local fe80::/10
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return "IPv6 Link-local (fe80::/10)"
            // IPv4-mapped IPv6 ::ffff:0:0/96
            val isIpv4Mapped = (0..9).all { bytes[it].toInt() == 0 } &&
                (bytes[10].toInt() and 0xFF) == 0xFF &&
                (bytes[11].toInt() and 0xFF) == 0xFF
            if (isIpv4Mapped) {
                val v4Bytes = bytes.copyOfRange(12, 16)
                val v4Addr = InetAddress.getByAddress(v4Bytes)
                return checkAddressBlockedReason(v4Addr)
            }
        }
        return null
    }
}
