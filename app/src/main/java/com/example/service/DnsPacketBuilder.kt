package com.example.service

object DnsPacketBuilder {

    fun buildIpv4UdpResponse(
        clientIp: ByteArray,
        clientPort: Int,
        serverIp: ByteArray,
        serverPort: Int,
        dnsPayload: ByteArray
    ): ByteArray {
        val udpLength = 8 + dnsPayload.size
        val totalLength = 20 + udpLength
        val packet = ByteArray(totalLength)

        // IPv4 Header (20 bytes)
        packet[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
        packet[1] = 0x00
        writeShort(packet, 2, totalLength)
        writeShort(packet, 4, 0) // Identification
        writeShort(packet, 6, 0x4000) // Don't fragment
        packet[8] = 64 // TTL
        packet[9] = 17 // UDP
        writeShort(packet, 10, 0) // Checksum placeholder
        System.arraycopy(serverIp, 0, packet, 12, 4) // Src IP = DNS Server
        System.arraycopy(clientIp, 0, packet, 16, 4) // Dst IP = Client

        val ipChecksum = onesComplementChecksum(packet, 0, 20)
        writeShort(packet, 10, ipChecksum)

        // UDP Header (8 bytes)
        writeShort(packet, 20, serverPort)
        writeShort(packet, 22, clientPort)
        writeShort(packet, 24, udpLength)
        writeShort(packet, 26, 0) // Checksum placeholder
        System.arraycopy(dnsPayload, 0, packet, 28, dnsPayload.size)

        val udpChecksum = computeIpv4UdpChecksum(serverIp, clientIp, packet, 20, udpLength)
        writeShort(packet, 26, if (udpChecksum == 0) 0xFFFF else udpChecksum)

        return packet
    }

    fun buildIpv6UdpResponse(
        clientIp: ByteArray,
        clientPort: Int,
        serverIp: ByteArray,
        serverPort: Int,
        dnsPayload: ByteArray
    ): ByteArray {
        val udpLength = 8 + dnsPayload.size
        val totalLength = 40 + udpLength
        val packet = ByteArray(totalLength)

        // IPv6 Header (40 bytes)
        packet[0] = 0x60.toByte() // Version 6
        packet[1] = 0x00
        packet[2] = 0x00
        packet[3] = 0x00
        writeShort(packet, 4, udpLength) // Payload length
        packet[6] = 17 // Next Header = UDP
        packet[7] = 64 // Hop Limit
        System.arraycopy(serverIp, 0, packet, 8, 16)
        System.arraycopy(clientIp, 0, packet, 24, 16)

        // UDP Header (8 bytes)
        writeShort(packet, 40, serverPort)
        writeShort(packet, 42, clientPort)
        writeShort(packet, 44, udpLength)
        writeShort(packet, 46, 0)
        System.arraycopy(dnsPayload, 0, packet, 48, dnsPayload.size)

        val udpChecksum = computeIpv6UdpChecksum(serverIp, clientIp, packet, 40, udpLength)
        writeShort(packet, 46, if (udpChecksum == 0) 0xFFFF else udpChecksum)

        return packet
    }

    fun buildIpv4TcpPacket(
        clientIp: ByteArray,
        clientPort: Int,
        serverIp: ByteArray,
        serverPort: Int,
        seqNum: Long,
        ackNum: Long,
        flags: Int,
        windowSize: Int = 65535,
        payload: ByteArray = ByteArray(0)
    ): ByteArray {
        val tcpHeaderLen = 20
        val tcpLen = tcpHeaderLen + payload.size
        val totalLen = 20 + tcpLen
        val packet = ByteArray(totalLen)

        // IPv4 Header (20 bytes)
        packet[0] = 0x45.toByte()
        packet[1] = 0x00
        writeShort(packet, 2, totalLen)
        writeShort(packet, 4, 0)
        writeShort(packet, 6, 0x4000)
        packet[8] = 64
        packet[9] = 6 // TCP
        writeShort(packet, 10, 0)
        System.arraycopy(serverIp, 0, packet, 12, 4)
        System.arraycopy(clientIp, 0, packet, 16, 4)
        writeShort(packet, 10, onesComplementChecksum(packet, 0, 20))

        // TCP Header (20 bytes)
        writeShort(packet, 20, serverPort)
        writeShort(packet, 22, clientPort)
        writeInt(packet, 24, seqNum)
        writeInt(packet, 28, ackNum)
        packet[32] = 0x50.toByte() // data offset = 5 (20 bytes)
        packet[33] = (flags and 0x3F).toByte()
        writeShort(packet, 34, windowSize.coerceIn(0, 65535))
        writeShort(packet, 36, 0)
        writeShort(packet, 38, 0)
        if (payload.isNotEmpty()) {
            System.arraycopy(payload, 0, packet, 40, payload.size)
        }

        val tcpChecksum = computeIpv4TransportChecksum(serverIp, clientIp, 6, packet, 20, tcpLen)
        writeShort(packet, 36, tcpChecksum)
        return packet
    }

    fun buildIpv6TcpPacket(
        clientIp: ByteArray,
        clientPort: Int,
        serverIp: ByteArray,
        serverPort: Int,
        seqNum: Long,
        ackNum: Long,
        flags: Int,
        windowSize: Int = 65535,
        payload: ByteArray = ByteArray(0)
    ): ByteArray {
        val tcpLen = 20 + payload.size
        val totalLen = 40 + tcpLen
        val packet = ByteArray(totalLen)

        // IPv6 Header (40 bytes)
        packet[0] = 0x60.toByte()
        packet[1] = 0x00
        packet[2] = 0x00
        packet[3] = 0x00
        writeShort(packet, 4, tcpLen)
        packet[6] = 6 // Next Header = TCP
        packet[7] = 64
        System.arraycopy(serverIp, 0, packet, 8, 16)
        System.arraycopy(clientIp, 0, packet, 24, 16)

        // TCP Header (20 bytes)
        writeShort(packet, 40, serverPort)
        writeShort(packet, 42, clientPort)
        writeInt(packet, 44, seqNum)
        writeInt(packet, 48, ackNum)
        packet[52] = 0x50.toByte()
        packet[53] = (flags and 0x3F).toByte()
        writeShort(packet, 54, windowSize.coerceIn(0, 65535))
        writeShort(packet, 56, 0)
        writeShort(packet, 58, 0)
        if (payload.isNotEmpty()) {
            System.arraycopy(payload, 0, packet, 60, payload.size)
        }

        val tcpChecksum = computeIpv6TransportChecksum(serverIp, clientIp, 6, packet, 40, tcpLen)
        writeShort(packet, 56, tcpChecksum)
        return packet
    }

    /**
     * Synthesizes a valid minimal DNS response with the TC (Truncated) bit set when a UDP
     * DNS reply exceeds the TUN interface MTU, prompting the OS resolver to retry over TCP/53.
     */
    fun buildTruncatedDnsResponse(dnsQuery: ByteArray, upstreamResponse: ByteArray): ByteArray? {
        if (dnsQuery.size < 12 || upstreamResponse.size < 12) return null
        val qdCount = ((dnsQuery[4].toInt() and 0xFF) shl 8) or (dnsQuery[5].toInt() and 0xFF)
        var offset = 12
        var q = 0
        while (q < qdCount.coerceAtMost(4) && offset < dnsQuery.size) {
            var hops = 0
            while (offset < dnsQuery.size && hops < 64) {
                hops++
                val len = dnsQuery[offset].toInt() and 0xFF
                if (len == 0) {
                    offset += 1
                    break
                }
                if ((len and 0xC0) == 0xC0) {
                    offset += 2
                    break
                }
                offset += 1 + len
            }
            offset += 4 // QTYPE + QCLASS
            q++
        }
        val questionEnd = offset.coerceAtMost(dnsQuery.size)
        val out = ByteArray(questionEnd)
        System.arraycopy(dnsQuery, 0, out, 0, questionEnd)
        // Copy header ID from query, QR=1 + TC=1 + upstream RCODE
        out[0] = upstreamResponse[0]
        out[1] = upstreamResponse[1]
        out[2] = ((upstreamResponse[2].toInt() and 0xFF) or 0x82).toByte() // QR(0x80) | TC(0x02)
        out[3] = (upstreamResponse[3].toInt() and 0xFF).toByte()
        writeShort(out, 6, 0)  // ANCOUNT = 0
        writeShort(out, 8, 0)  // NSCOUNT = 0
        writeShort(out, 10, 0) // ARCOUNT = 0
        return out
    }

    private fun computeIpv4UdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int = computeIpv4TransportChecksum(srcIp, dstIp, 17, packet, udpOffset, udpLength)

    private fun computeIpv6UdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int = computeIpv6TransportChecksum(srcIp, dstIp, 17, packet, udpOffset, udpLength)

    private fun computeIpv4TransportChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        protocol: Int,
        packet: ByteArray,
        transportOffset: Int,
        transportLength: Int
    ): Int {
        val pseudo = ByteArray(12 + transportLength)
        System.arraycopy(srcIp, 0, pseudo, 0, 4)
        System.arraycopy(dstIp, 0, pseudo, 4, 4)
        pseudo[8] = 0
        pseudo[9] = (protocol and 0xFF).toByte()
        writeShort(pseudo, 10, transportLength)
        System.arraycopy(packet, transportOffset, pseudo, 12, transportLength)
        return onesComplementChecksum(pseudo, 0, pseudo.size)
    }

    private fun computeIpv6TransportChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        protocol: Int,
        packet: ByteArray,
        transportOffset: Int,
        transportLength: Int
    ): Int {
        val pseudo = ByteArray(40 + transportLength)
        System.arraycopy(srcIp, 0, pseudo, 0, 16)
        System.arraycopy(dstIp, 0, pseudo, 16, 16)
        pseudo[32] = ((transportLength ushr 24) and 0xFF).toByte()
        pseudo[33] = ((transportLength ushr 16) and 0xFF).toByte()
        pseudo[34] = ((transportLength ushr 8) and 0xFF).toByte()
        pseudo[35] = (transportLength and 0xFF).toByte()
        pseudo[39] = (protocol and 0xFF).toByte()
        System.arraycopy(packet, transportOffset, pseudo, 40, transportLength)
        return onesComplementChecksum(pseudo, 0, pseudo.size)
    }

    internal fun onesComplementChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun writeShort(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun writeInt(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }
}
