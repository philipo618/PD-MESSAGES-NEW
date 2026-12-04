package com.example.update

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PSSParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.jar.JarEntry
import java.util.jar.JarFile

/**
 * Result of direct, on-device cryptographic verification of an APK binary's signature block
 * (APK Signature Scheme v2 / v3, with strict v1 JAR fallback only when no v2/v3 block exists).
 */
sealed class ApkCryptoVerificationResult {
  data class Verified(
    val signerCertSha256Digests: Set<String>,
    val pastSignerCertSha256Digests: Set<String>,
    val verifiedSchemes: Set<String>,
  ) : ApkCryptoVerificationResult()

  data class Unsigned(val reason: String) : ApkCryptoVerificationResult()

  data class Failed(val reason: String) : ApkCryptoVerificationResult()
}

/**
 * Pure-Kotlin cryptographic verifier for Android APK Signature Scheme v2 (0x7109871a),
 * v3 (0xf05368c0), and v1 JAR signatures. Designed to work identically across Android 7–16+
 * without relying solely on PackageManager.getPackageArchiveInfo OEM/AOSP quirks (e.g. Android 9/10
 * GET_SIGNING_CERTIFICATES returning null signingInfo).
 */
object ApkSigningBlockVerifier {

  private const val APK_SIG_BLOCK_MAGIC_HI = 0x3234206b636f6c42L // "Block 42" LE
  private const val APK_SIG_BLOCK_MAGIC_LO = 0x20676953204b5041L // "APK Sig " LE
  private const val APK_SIGNATURE_SCHEME_V2_BLOCK_ID = 0x7109871a
  private const val APK_SIGNATURE_SCHEME_V3_BLOCK_ID = 0xf05368c0.toInt()
  private const val PROOF_OF_ROTATION_ATTR_ID = 0x3ba06f8c

  private const val ZIP_EOCD_SIG = 0x06054b50
  private const val ZIP_EOCD_MIN_SIZE = 22
  private const val ZIP_EOCD_MAX_COMMENT = 65535
  private const val ZIP_EOCD_CD_SIZE_OFFSET = 12
  private const val ZIP_EOCD_CD_OFFSET_OFFSET = 16
  private const val CHUNK_SIZE_BYTES = 1024 * 1024 // 1 MiB

  private enum class DigestAlg(val jcaName: String, val strength: Int) {
    CHUNKED_SHA256("SHA-256", 1),
    VERITY_CHUNKED_SHA256("SHA-256", 2),
    CHUNKED_SHA512("SHA-512", 3),
  }

  private data class SigAlgSpec(
    val jcaSigAlg: String,
    val keyAlg: String,
    val digestAlg: DigestAlg,
    val pssSpec: PSSParameterSpec? = null,
  )

  private fun sigAlgSpec(algId: Int): SigAlgSpec? =
    when (algId) {
      0x0101 ->
        SigAlgSpec(
          jcaSigAlg = "SHA256withRSA/PSS",
          keyAlg = "RSA",
          digestAlg = DigestAlg.CHUNKED_SHA256,
          pssSpec = PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1),
        )
      0x0102 ->
        SigAlgSpec(
          jcaSigAlg = "SHA512withRSA/PSS",
          keyAlg = "RSA",
          digestAlg = DigestAlg.CHUNKED_SHA512,
          pssSpec = PSSParameterSpec("SHA-512", "MGF1", MGF1ParameterSpec.SHA512, 64, 1),
        )
      0x0103 -> SigAlgSpec("SHA256withRSA", "RSA", DigestAlg.CHUNKED_SHA256)
      0x0104 -> SigAlgSpec("SHA512withRSA", "RSA", DigestAlg.CHUNKED_SHA512)
      0x0201 -> SigAlgSpec("SHA256withECDSA", "EC", DigestAlg.CHUNKED_SHA256)
      0x0202 -> SigAlgSpec("SHA512withECDSA", "EC", DigestAlg.CHUNKED_SHA512)
      0x0301 -> SigAlgSpec("SHA256withDSA", "DSA", DigestAlg.CHUNKED_SHA256)
      else -> null
    }

  fun verify(apkFile: File): ApkCryptoVerificationResult {
    if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < ZIP_EOCD_MIN_SIZE) {
      return ApkCryptoVerificationResult.Failed("Downloaded APK is missing or incomplete.")
    }

    return try {
      RandomAccessFile(apkFile, "r").use { raf ->
        val fileLen = raf.length()
        val eocdOffset = findEocdOffset(raf, fileLen)
          ?: return ApkCryptoVerificationResult.Failed("APK ZIP End-of-Central-Directory record not found or corrupted.")

        val eocdBytes = ByteArray((fileLen - eocdOffset).toInt())
        raf.seek(eocdOffset)
        raf.readFully(eocdBytes)
        val eocdBuf = ByteBuffer.wrap(eocdBytes).order(ByteOrder.LITTLE_ENDIAN)
        val diskNum = eocdBuf.getShort(4).toInt() and 0xFFFF
        val cdDiskNum = eocdBuf.getShort(6).toInt() and 0xFFFF
        if (diskNum != 0 || cdDiskNum != 0) {
          return ApkCryptoVerificationResult.Failed("Multi-disk ZIP archives are not valid Android APKs.")
        }
        val cdSize = eocdBuf.getInt(ZIP_EOCD_CD_SIZE_OFFSET).toLong() and 0xFFFFFFFFL
        val cdOffset = eocdBuf.getInt(ZIP_EOCD_CD_OFFSET_OFFSET).toLong() and 0xFFFFFFFFL
        if (cdOffset == 0xFFFFFFFFL || cdSize == 0xFFFFFFFFL) {
          return ApkCryptoVerificationResult.Failed("ZIP64 APKs are not supported.")
        }
        if (cdOffset + cdSize != eocdOffset) {
          return ApkCryptoVerificationResult.Failed("APK ZIP Central Directory layout is corrupted or truncated.")
        }

        val sigBlocks = findApkSigningBlocks(raf, cdOffset)
        if (sigBlocks != null) {
          val v3Block = sigBlocks[APK_SIGNATURE_SCHEME_V3_BLOCK_ID]
          val v2Block = sigBlocks[APK_SIGNATURE_SCHEME_V2_BLOCK_ID]
          if (v3Block != null || v2Block != null) {
            val schemes = linkedSetOf<String>()
            val activeCerts = linkedSetOf<String>()
            val pastCerts = linkedSetOf<String>()
            val blockOffset = sigBlocks.blockOffset

            if (v3Block != null) {
              val v3Res =
                verifySchemeBlock(
                  raf = raf,
                  blockBytes = v3Block,
                  isV3 = true,
                  signingBlockOffset = blockOffset,
                  cdOffset = cdOffset,
                  eocdOffset = eocdOffset,
                  eocdBytes = eocdBytes,
                )
              when (v3Res) {
                is SchemeVerifyOutcome.Failed -> return ApkCryptoVerificationResult.Failed(v3Res.reason)
                is SchemeVerifyOutcome.Success -> {
                  schemes += "v3"
                  activeCerts += v3Res.activeCertSha256
                  pastCerts += v3Res.pastCertSha256
                }
              }
            }

            if (v2Block != null) {
              val v2Res =
                verifySchemeBlock(
                  raf = raf,
                  blockBytes = v2Block,
                  isV3 = false,
                  signingBlockOffset = blockOffset,
                  cdOffset = cdOffset,
                  eocdOffset = eocdOffset,
                  eocdBytes = eocdBytes,
                )
              when (v2Res) {
                is SchemeVerifyOutcome.Failed -> return ApkCryptoVerificationResult.Failed(v2Res.reason)
                is SchemeVerifyOutcome.Success -> {
                  schemes += "v2"
                  if (activeCerts.isEmpty()) {
                    activeCerts += v2Res.activeCertSha256
                  } else if (v2Res.activeCertSha256.none { it in activeCerts || it in pastCerts }) {
                    return ApkCryptoVerificationResult.Failed("APK v2 and v3 signer certificates do not match.")
                  }
                }
              }
            }

            return ApkCryptoVerificationResult.Verified(
              signerCertSha256Digests = activeCerts,
              pastSignerCertSha256Digests = pastCerts,
              verifiedSchemes = schemes,
            )
          }
        }
      }

      // No APK Signing Block v2/v3 found: allow strict JAR v1 fallback ONLY when v2/v3 is absent
      verifyV1JarFallback(apkFile)
    } catch (t: Throwable) {
      ApkCryptoVerificationResult.Failed("Failed to verify APK signature: ${t.localizedMessage ?: "corrupt archive"}")
    }
  }

  private sealed class SchemeVerifyOutcome {
    data class Success(val activeCertSha256: Set<String>, val pastCertSha256: Set<String>) : SchemeVerifyOutcome()
    data class Failed(val reason: String) : SchemeVerifyOutcome()
  }

  private class ParsedSigningBlocks(
    val blockOffset: Long,
    val entries: Map<Int, ByteArray>,
  ) {
    operator fun get(id: Int): ByteArray? = entries[id]
  }

  private fun findEocdOffset(raf: RandomAccessFile, fileLen: Long): Long? {
    val maxSearch = minOf(fileLen, (ZIP_EOCD_MIN_SIZE + ZIP_EOCD_MAX_COMMENT).toLong()).toInt()
    val bufStart = fileLen - maxSearch
    val buf = ByteArray(maxSearch)
    raf.seek(bufStart)
    raf.readFully(buf)
    val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
    for (i in maxSearch - ZIP_EOCD_MIN_SIZE downTo 0) {
      if (bb.getInt(i) == ZIP_EOCD_SIG) {
        val commentLen = bb.getShort(i + 20).toInt() and 0xFFFF
        if (i + ZIP_EOCD_MIN_SIZE + commentLen == maxSearch) {
          return bufStart + i
        }
      }
    }
    return null
  }

  private fun findApkSigningBlocks(raf: RandomAccessFile, cdOffset: Long): ParsedSigningBlocks? {
    if (cdOffset < 32L) return null
    val footer = ByteArray(24)
    raf.seek(cdOffset - 24L)
    raf.readFully(footer)
    val fb = ByteBuffer.wrap(footer).order(ByteOrder.LITTLE_ENDIAN)
    val sizeInFooter = fb.getLong(0)
    val magicLo = fb.getLong(8)
    val magicHi = fb.getLong(16)
    if (magicLo != APK_SIG_BLOCK_MAGIC_LO || magicHi != APK_SIG_BLOCK_MAGIC_HI) {
      return null
    }
    if (sizeInFooter < 24L || sizeInFooter > cdOffset - 8L) {
      return null
    }
    val blockSizeInt = sizeInFooter.toInt()
    val blockStart = cdOffset - 8L - sizeInFooter
    if (blockStart < 0L) return null

    val headerBuf = ByteArray(8)
    raf.seek(blockStart)
    raf.readFully(headerBuf)
    val sizeInHeader = ByteBuffer.wrap(headerBuf).order(ByteOrder.LITTLE_ENDIAN).getLong(0)
    if (sizeInHeader != sizeInFooter) {
      return null
    }

    val pairsSize = blockSizeInt - 24
    val pairsBytes = ByteArray(pairsSize)
    raf.seek(blockStart + 8L)
    raf.readFully(pairsBytes)
    val pb = ByteBuffer.wrap(pairsBytes).order(ByteOrder.LITTLE_ENDIAN)
    val map = linkedMapOf<Int, ByteArray>()
    while (pb.hasRemaining()) {
      if (pb.remaining() < 12) return null
      val len = pb.long
      if (len < 4L || len > pb.remaining()) return null
      val id = pb.int
      val value = ByteArray((len - 4L).toInt())
      pb.get(value)
      map[id] = value
    }
    return ParsedSigningBlocks(blockStart, map)
  }

  private fun verifySchemeBlock(
    raf: RandomAccessFile,
    blockBytes: ByteArray,
    isV3: Boolean,
    signingBlockOffset: Long,
    cdOffset: Long,
    eocdOffset: Long,
    eocdBytes: ByteArray,
  ): SchemeVerifyOutcome {
    val root = ByteBuffer.wrap(blockBytes).order(ByteOrder.LITTLE_ENDIAN)
    val signersSeq = readLenPrefixedSlice(root)
      ?: return SchemeVerifyOutcome.Failed("Malformed APK signing block: missing signers.")
    if (!signersSeq.hasRemaining()) {
      return SchemeVerifyOutcome.Failed("APK signing block contains zero signers.")
    }

    val cf = CertificateFactory.getInstance("X.509")
    val activeCerts = linkedSetOf<String>()
    val pastCerts = linkedSetOf<String>()
    val verifiedDigests = mutableMapOf<DigestAlg, ByteArray>()
    var signerCount = 0

    while (signersSeq.hasRemaining()) {
      signerCount++
      val signerBuf = readLenPrefixedSlice(signersSeq)
        ?: return SchemeVerifyOutcome.Failed("Malformed signer record in APK signing block.")
      val signedDataBytes = readLenPrefixedBytes(signerBuf)
        ?: return SchemeVerifyOutcome.Failed("Missing signedData in APK signer.")
      if (isV3) {
        if (signerBuf.remaining() < 8) return SchemeVerifyOutcome.Failed("Malformed v3 signer SDK range.")
        val minSdk = signerBuf.int
        val maxSdk = signerBuf.int
        if (minSdk > maxSdk) {
          return SchemeVerifyOutcome.Failed("Invalid v3 signer SDK bounds.")
        }
      }
      val signaturesBuf = readLenPrefixedSlice(signerBuf)
        ?: return SchemeVerifyOutcome.Failed("Missing signatures sequence in APK signer.")
      val publicKeyBytes = readLenPrefixedBytes(signerBuf)
        ?: return SchemeVerifyOutcome.Failed("Missing public key in APK signer.")

      var bestSigAlgId: Int? = null
      var bestSigSpec: SigAlgSpec? = null
      var bestSigBytes: ByteArray? = null
      val sigAlgIdsSeen = mutableListOf<Int>()

      while (signaturesBuf.hasRemaining()) {
        val sigRecord = readLenPrefixedSlice(signaturesBuf)
          ?: return SchemeVerifyOutcome.Failed("Malformed signature record.")
        if (sigRecord.remaining() < 8) return SchemeVerifyOutcome.Failed("Truncated signature record.")
        val algId = sigRecord.int
        val sigBytes = readLenPrefixedBytes(sigRecord)
          ?: return SchemeVerifyOutcome.Failed("Missing signature bytes.")
        sigAlgIdsSeen += algId
        val spec = sigAlgSpec(algId) ?: continue
        if (bestSigSpec == null || spec.digestAlg.strength > bestSigSpec.digestAlg.strength) {
          bestSigAlgId = algId
          bestSigSpec = spec
          bestSigBytes = sigBytes
        }
      }

      if (bestSigSpec == null || bestSigBytes == null || bestSigAlgId == null) {
        return SchemeVerifyOutcome.Failed("No supported cryptographic signature algorithm found (${sigAlgIdsSeen.joinToString()}).")
      }

      // Cryptographically verify public key + signature over signedDataBytes
      val pubKey = KeyFactory.getInstance(bestSigSpec.keyAlg).generatePublic(X509EncodedKeySpec(publicKeyBytes))
      val verifier = Signature.getInstance(bestSigSpec.jcaSigAlg)
      bestSigSpec.pssSpec?.let { verifier.setParameter(it) }
      verifier.initVerify(pubKey)
      verifier.update(signedDataBytes)
      if (!verifier.verify(bestSigBytes)) {
        return SchemeVerifyOutcome.Failed("APK cryptographic signature verification failed.")
      }

      // Parse signedData
      val sdBuf = ByteBuffer.wrap(signedDataBytes).order(ByteOrder.LITTLE_ENDIAN)
      val digestsBuf = readLenPrefixedSlice(sdBuf)
        ?: return SchemeVerifyOutcome.Failed("Missing content digests in signedData.")
      val digestsByAlgId = mutableMapOf<Int, ByteArray>()
      while (digestsBuf.hasRemaining()) {
        val digRecord = readLenPrefixedSlice(digestsBuf)
          ?: return SchemeVerifyOutcome.Failed("Malformed digest record in signedData.")
        if (digRecord.remaining() < 8) return SchemeVerifyOutcome.Failed("Truncated digest record.")
        val algId = digRecord.int
        val digestBytes = readLenPrefixedBytes(digRecord)
          ?: return SchemeVerifyOutcome.Failed("Missing digest payload.")
        digestsByAlgId[algId] = digestBytes
      }

      val expectedContentDigest = digestsByAlgId[bestSigAlgId]
        ?: return SchemeVerifyOutcome.Failed("Signed APK missing content digest for verified signature algorithm.")

      val certsBuf = readLenPrefixedSlice(sdBuf)
        ?: return SchemeVerifyOutcome.Failed("Missing certificates in signedData.")
      if (!certsBuf.hasRemaining()) {
        return SchemeVerifyOutcome.Failed("APK signer contains no X.509 certificates.")
      }
      val leafCertBytes = readLenPrefixedBytes(certsBuf)
        ?: return SchemeVerifyOutcome.Failed("Malformed leaf X.509 certificate.")
      val leafCert = cf.generateCertificate(ByteArrayInputStream(leafCertBytes)) as X509Certificate
      if (!leafCert.publicKey.encoded.contentEquals(publicKeyBytes)) {
        return SchemeVerifyOutcome.Failed("APK signing certificate public key does not match signer public key.")
      }

      val md256 = MessageDigest.getInstance("SHA-256")
      activeCerts += sha256Hex(md256, leafCert.encoded)

      if (isV3 && sdBuf.hasRemaining()) {
        // Skip v3 minSdk & maxSdk inside signedData
        if (sdBuf.remaining() >= 8) {
          sdBuf.int
          sdBuf.int
        }
        val attrsBuf = readLenPrefixedSlice(sdBuf)
        if (attrsBuf != null) {
          while (attrsBuf.hasRemaining()) {
            val attr = readLenPrefixedSlice(attrsBuf) ?: break
            if (attr.remaining() < 4) break
            val attrId = attr.int
            if (attrId == PROOF_OF_ROTATION_ATTR_ID) {
              val remaining = ByteArray(attr.remaining())
              attr.get(remaining)
              parseProofOfRotation(remaining, cf, md256, leafCert.encoded)?.let { pastCerts += it }
            }
          }
        }
      }

      verifiedDigests[bestSigSpec.digestAlg] = expectedContentDigest
    }

    if (signerCount == 0 || activeCerts.isEmpty()) {
      return SchemeVerifyOutcome.Failed("No valid signers verified.")
    }

    // Verify APK chunked SHA-256 / SHA-512 content digests across Sections 1, 3, and patched EOCD (Section 4)
    val patchedEocd = eocdBytes.copyOf()
    ByteBuffer.wrap(patchedEocd).order(ByteOrder.LITTLE_ENDIAN).putInt(ZIP_EOCD_CD_OFFSET_OFFSET, signingBlockOffset.toInt())

    for ((alg, expectedDigest) in verifiedDigests) {
      val actualDigest =
        computeApkContentDigest(
          raf = raf,
          alg = alg,
          section1End = signingBlockOffset,
          section3Start = cdOffset,
          section3End = eocdOffset,
          patchedEocd = patchedEocd,
        )
      if (!actualDigest.contentEquals(expectedDigest)) {
        return SchemeVerifyOutcome.Failed("APK content digest verification failed (file may be corrupted or tampered).")
      }
    }

    return SchemeVerifyOutcome.Success(activeCerts, pastCerts)
  }

  private fun parseProofOfRotation(
    lineageBytes: ByteArray,
    cf: CertificateFactory,
    md256: MessageDigest,
    leafCertEncoded: ByteArray,
  ): Set<String>? {
    return runCatching {
      val buf = ByteBuffer.wrap(lineageBytes).order(ByteOrder.LITTLE_ENDIAN)
      if (buf.remaining() < 4) return null
      buf.int // version
      val historyCerts = linkedSetOf<String>()
      var prevCert: X509Certificate? = null
      while (buf.hasRemaining()) {
        val node = readLenPrefixedSlice(buf) ?: return null
        val signedDataBytes = readLenPrefixedBytes(node) ?: return null
        val nextFlags = node.int
        val sigAlgId = node.int
        val signatureBytes = readLenPrefixedBytes(node) ?: return null

        val sd = ByteBuffer.wrap(signedDataBytes).order(ByteOrder.LITTLE_ENDIAN)
        val certBytes = readLenPrefixedBytes(sd) ?: return null
        val cert = cf.generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
        if (prevCert != null) {
          val spec = sigAlgSpec(sigAlgId) ?: return null
          val verifier = Signature.getInstance(spec.jcaSigAlg)
          spec.pssSpec?.let { verifier.setParameter(it) }
          verifier.initVerify(prevCert.publicKey)
          verifier.update(signedDataBytes)
          if (!verifier.verify(signatureBytes)) return null
        }
        historyCerts += sha256Hex(md256, cert.encoded)
        prevCert = cert
        // Touch nextFlags to preserve consumption
        if (nextFlags == Int.MIN_VALUE) break
      }
      if (prevCert != null && !prevCert.encoded.contentEquals(leafCertEncoded)) {
        return null
      }
      historyCerts
    }.getOrNull()
  }

  private fun computeApkContentDigest(
    raf: RandomAccessFile,
    alg: DigestAlg,
    section1End: Long,
    section3Start: Long,
    section3End: Long,
    patchedEocd: ByteArray,
  ): ByteArray {
    val chunkMd = MessageDigest.getInstance(alg.jcaName)
    val chunkDigests = mutableListOf<ByteArray>()
    val buf = ByteArray(64 * 1024)
    val prefix = ByteArray(5)

    fun hashRange(start: Long, end: Long) {
      var pos = start
      while (pos < end) {
        val chunkLen = minOf(CHUNK_SIZE_BYTES.toLong(), end - pos).toInt()
        chunkMd.reset()
        prefix[0] = 0xa5.toByte()
        ByteBuffer.wrap(prefix, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(chunkLen)
        chunkMd.update(prefix)

        var rem = chunkLen
        raf.seek(pos)
        while (rem > 0) {
          val toRead = minOf(rem, buf.size)
          val read = raf.read(buf, 0, toRead)
          if (read <= 0) throw IllegalStateException("Unexpected EOF while hashing APK.")
          chunkMd.update(buf, 0, read)
          rem -= read
        }
        chunkDigests += chunkMd.digest()
        pos += chunkLen
      }
    }

    hashRange(0L, section1End)
    hashRange(section3Start, section3End)

    // Section 4 (patched EOCD, typically 22 bytes)
    chunkMd.reset()
    prefix[0] = 0xa5.toByte()
    ByteBuffer.wrap(prefix, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(patchedEocd.size)
    chunkMd.update(prefix)
    chunkMd.update(patchedEocd)
    chunkDigests += chunkMd.digest()

    val rootMd = MessageDigest.getInstance(alg.jcaName)
    prefix[0] = 0x5a.toByte()
    ByteBuffer.wrap(prefix, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(chunkDigests.size)
    rootMd.update(prefix)
    for (cd in chunkDigests) {
      rootMd.update(cd)
    }
    return rootMd.digest()
  }

  private fun verifyV1JarFallback(apkFile: File): ApkCryptoVerificationResult {
    return try {
      JarFile(apkFile, true).use { jar ->
        var manifestCerts: Set<String>? = null
        val buffer = ByteArray(16 * 1024)
        val md = MessageDigest.getInstance("SHA-256")
        val entries = jar.entries()
        var verifiedEntries = 0
        var hasManifestEntry = false

        while (entries.hasMoreElements()) {
          val entry: JarEntry = entries.nextElement()
          if (entry.isDirectory || entry.name.startsWith("META-INF/", ignoreCase = true)) continue
          jar.getInputStream(entry).use { input ->
            while (input.read(buffer) != -1) {
              // Consuming stream triggers JarVerifier digest & signature validation
            }
          }
          val entryCerts =
            entry.certificates
              ?.filterIsInstance<X509Certificate>()
              ?.map { sha256Hex(md, it.encoded) }
              ?.toSet()
              .orEmpty()
          if (entryCerts.isEmpty()) {
            return ApkCryptoVerificationResult.Unsigned(
              "Downloaded APK is unsigned or has no readable signing certificate.",
            )
          }
          if (entry.name == "AndroidManifest.xml") {
            hasManifestEntry = true
          }
          if (manifestCerts == null) {
            manifestCerts = entryCerts
          } else if (manifestCerts != entryCerts) {
            return ApkCryptoVerificationResult.Failed("APK entries are inconsistently signed.")
          }
          verifiedEntries++
        }

        val finalCerts = manifestCerts.orEmpty()
        if (!hasManifestEntry || verifiedEntries == 0 || finalCerts.isEmpty()) {
          ApkCryptoVerificationResult.Unsigned(
            "Downloaded APK is unsigned or has no readable signing certificate.",
          )
        } else {
          ApkCryptoVerificationResult.Verified(
            signerCertSha256Digests = finalCerts,
            pastSignerCertSha256Digests = emptySet(),
            verifiedSchemes = setOf("v1"),
          )
        }
      }
    } catch (se: SecurityException) {
      ApkCryptoVerificationResult.Failed("APK v1 signature validation failed: ${se.localizedMessage ?: "security error"}")
    } catch (t: Throwable) {
      ApkCryptoVerificationResult.Failed("Could not inspect APK JAR signatures: ${t.localizedMessage ?: "corrupt archive"}")
    }
  }

  private fun readLenPrefixedSlice(buf: ByteBuffer): ByteBuffer? {
    if (buf.remaining() < 4) return null
    val len = buf.int
    if (len < 0 || len > buf.remaining()) return null
    val slice = buf.slice().order(ByteOrder.LITTLE_ENDIAN)
    slice.limit(len)
    buf.position(buf.position() + len)
    return slice
  }

  private fun readLenPrefixedBytes(buf: ByteBuffer): ByteArray? {
    if (buf.remaining() < 4) return null
    val len = buf.int
    if (len < 0 || len > buf.remaining()) return null
    val bytes = ByteArray(len)
    buf.get(bytes)
    return bytes
  }

  private fun sha256Hex(md: MessageDigest, data: ByteArray): String {
    md.reset()
    return md.digest(data).joinToString("") { "%02x".format(it) }
  }
}
