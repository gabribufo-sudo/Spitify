package com.gabribu.spitify.playback.remote

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

private const val MAX_REMOTE_REQUEST_BYTES = 16 * 1024
private val HEADER_TERMINATOR = byteArrayOf(13, 10, 13, 10)

internal fun readRemoteHttpRequest(input: InputStream): String {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(1024)
    var headerEnd = -1

    while (headerEnd < 0) {
        val count = input.read(buffer)
        if (count < 0) throw EOFException("Remote client closed before sending HTTP headers")
        if (bytes.size() + count > MAX_REMOTE_REQUEST_BYTES) {
            throw IOException("Remote request headers exceed the size limit")
        }
        bytes.write(buffer, 0, count)
        headerEnd = bytes.toByteArray().indexOfHeaderTerminator()
    }

    val current = bytes.toByteArray()
    val headers = String(current, 0, headerEnd, StandardCharsets.US_ASCII)
    val contentLengthHeader = headers.lineSequence()
        .drop(1)
        .firstOrNull { it.substringBefore(':').trim().equals("Content-Length", ignoreCase = true) }
    val contentLength = contentLengthHeader?.substringAfter(':')?.trim()?.toIntOrNull()
        ?: if (contentLengthHeader == null) 0 else throw IOException("Invalid Content-Length")
    if (contentLength < 0 || headerEnd + HEADER_TERMINATOR.size + contentLength > MAX_REMOTE_REQUEST_BYTES) {
        throw IOException("Remote request body exceeds the size limit")
    }

    val requestSize = headerEnd + HEADER_TERMINATOR.size + contentLength
    while (bytes.size() < requestSize) {
        val count = input.read(buffer, 0, minOf(buffer.size, requestSize - bytes.size()))
        if (count < 0) throw EOFException("Remote client closed before sending the full HTTP body")
        bytes.write(buffer, 0, count)
    }

    return String(bytes.toByteArray(), 0, requestSize, StandardCharsets.UTF_8)
}

private fun ByteArray.indexOfHeaderTerminator(): Int {
    for (index in 0..size - HEADER_TERMINATOR.size) {
        if (HEADER_TERMINATOR.indices.all { this[index + it] == HEADER_TERMINATOR[it] }) return index
    }
    return -1
}

internal fun ipv4AddressFromLittleEndianInt(address: Int) = java.net.InetAddress.getByAddress(
    byteArrayOf(
        address.toByte(),
        (address ushr 8).toByte(),
        (address ushr 16).toByte(),
        (address ushr 24).toByte(),
    ),
)
