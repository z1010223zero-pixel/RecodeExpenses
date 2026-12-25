package com.example.recordexpenses.domain

import com.example.recordexpenses.ProfileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class CloudSyncPolicyTest {

    @Test
    fun resolveWebDavUrls_normalizesSlashesAndParentDirectories() {
        val fileUrl = CloudSyncPolicy.resolveWebDavFileUrl(
            "https://dav.jianguoyun.com/dav/",
            "/RecordExpenses/sub/record-expenses-sync.zip"
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/RecordExpenses/sub/record-expenses-sync.zip",
            fileUrl
        )

        val dirs = CloudSyncPolicy.resolveWebDavParentDirectoryUrls(
            "https://dav.jianguoyun.com/dav/",
            "RecordExpenses/sub/record-expenses-sync.zip"
        )
        assertEquals(
            listOf(
                "https://dav.jianguoyun.com/dav/RecordExpenses/",
                "https://dav.jianguoyun.com/dav/RecordExpenses/sub/"
            ),
            dirs
        )
    }

    @Test
    fun signS3Request_generatesValidAwsSigV4Header() {
        val signedDefault = CloudSyncPolicy.signS3Request(
            method = "PUT",
            endpoint = "https://s3.us-east-1.amazonaws.com",
            bucket = "my-ledger-bucket",
            objectKey = "RecordExpenses/record-expenses-sync.zip",
            region = "us-east-1",
            accessKey = "AKIAIOSFODNN7EXAMPLE",
            secretKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            payloadBytes = "hello".toByteArray(),
            amzDate = "20261106T120000Z"
        )
        val signedExplicitPath = CloudSyncPolicy.signS3Request(
            method = "PUT",
            endpoint = "https://s3.us-east-1.amazonaws.com",
            bucket = "my-ledger-bucket",
            objectKey = "RecordExpenses/record-expenses-sync.zip",
            region = "us-east-1",
            accessKey = "AKIAIOSFODNN7EXAMPLE",
            secretKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            payloadBytes = "hello".toByteArray(),
            amzDate = "20261106T120000Z",
            useVirtualHostedStyle = false
        )
        assertEquals(signedDefault, signedExplicitPath)
        assertEquals(
            "https://s3.us-east-1.amazonaws.com/my-ledger-bucket/RecordExpenses/record-expenses-sync.zip",
            signedDefault.url
        )
        assertEquals("s3.us-east-1.amazonaws.com", signedDefault.hostHeader)
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", signedDefault.payloadSha256)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20261106/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;x-amz-content-sha256;x-amz-date, " +
                "Signature=4857d041ccb676e7475105037b3e3e7987c2775530fb6eca12640ed3cc20ec85",
            signedDefault.authorizationHeader
        )
    }

    @Test
    fun signS3Request_virtualHostedStyleAwsS3MatchesCanonicalSigV4() {
        val signed = CloudSyncPolicy.signS3Request(
            method = "PUT",
            endpoint = "https://s3.us-east-1.amazonaws.com/",
            bucket = "my-ledger-bucket",
            objectKey = "/RecordExpenses/record-expenses-sync.zip",
            region = "us-east-1",
            accessKey = "AKIAIOSFODNN7EXAMPLE",
            secretKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            payloadBytes = "hello".toByteArray(),
            amzDate = "20261106T120000Z",
            useVirtualHostedStyle = true
        )
        assertEquals(
            "https://my-ledger-bucket.s3.us-east-1.amazonaws.com/RecordExpenses/record-expenses-sync.zip",
            signed.url
        )
        assertEquals("my-ledger-bucket.s3.us-east-1.amazonaws.com", signed.hostHeader)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20261106/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;x-amz-content-sha256;x-amz-date, " +
                "Signature=ade47ac61b6fd26b208817af5387adb34e6e0be9f8d222096fd51feeb23dcd89",
            signed.authorizationHeader
        )

        val pathStyle = CloudSyncPolicy.signS3Request(
            method = "PUT",
            endpoint = "https://s3.us-east-1.amazonaws.com",
            bucket = "my-ledger-bucket",
            objectKey = "RecordExpenses/record-expenses-sync.zip",
            region = "us-east-1",
            accessKey = "AKIAIOSFODNN7EXAMPLE",
            secretKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            payloadBytes = "hello".toByteArray(),
            amzDate = "20261106T120000Z",
            useVirtualHostedStyle = false
        )
        assertNotEquals(pathStyle.authorizationHeader, signed.authorizationHeader)
        assertNotEquals(pathStyle.hostHeader, signed.hostHeader)
    }

    @Test
    fun signS3Request_virtualHostedStyleAliyunOssAndTencentCosPutAndGet() {
        val ossPut = CloudSyncPolicy.signS3Request(
            method = "PUT",
            endpoint = "https://oss-cn-hangzhou.aliyuncs.com",
            bucket = "record-oss",
            objectKey = "RecordExpenses/record-expenses-sync.zip.sync-v1",
            region = "cn-hangzhou",
            accessKey = "LTAI5tTestKey",
            secretKey = "OssSecretKey123456",
            payloadBytes = "oss-payload".toByteArray(),
            amzDate = "20261106T120000Z",
            useVirtualHostedStyle = true
        )
        assertEquals(
            "https://record-oss.oss-cn-hangzhou.aliyuncs.com/RecordExpenses/record-expenses-sync.zip.sync-v1",
            ossPut.url
        )
        assertEquals("record-oss.oss-cn-hangzhou.aliyuncs.com", ossPut.hostHeader)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=LTAI5tTestKey/20261106/cn-hangzhou/s3/aws4_request, " +
                "SignedHeaders=host;x-amz-content-sha256;x-amz-date, " +
                "Signature=b978603425bb792a7fcf74abba1a3e29232af0d13d2c2754ac40cbbc585a3eb4",
            ossPut.authorizationHeader
        )

        val cosGet = CloudSyncPolicy.signS3Request(
            method = "GET",
            endpoint = "https://cos.ap-guangzhou.myqcloud.com/",
            bucket = "ledger-1250000000",
            objectKey = "RecordExpenses/record-expenses-sync.zip.sync-v1",
            region = "ap-guangzhou",
            accessKey = "AKIDTestKey",
            secretKey = "CosSecretKey123456",
            payloadBytes = ByteArray(0),
            amzDate = "20261106T120000Z",
            useVirtualHostedStyle = true
        )
        assertEquals(
            "https://ledger-1250000000.cos.ap-guangzhou.myqcloud.com/RecordExpenses/record-expenses-sync.zip.sync-v1",
            cosGet.url
        )
        assertEquals("ledger-1250000000.cos.ap-guangzhou.myqcloud.com", cosGet.hostHeader)
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", cosGet.payloadSha256)
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIDTestKey/20261106/ap-guangzhou/s3/aws4_request, " +
                "SignedHeaders=host;x-amz-content-sha256;x-amz-date, " +
                "Signature=2b6f567737e630ec1076b1e18146b377f281d0027e4cc3e7a2be21ae4bb89b04",
            cosGet.authorizationHeader
        )
    }

    @Test
    fun signS3Request_handlesPortsBasePathUtf8EncodingAndDefaults() {
        val customPort = CloudSyncPolicy.signS3Request(
            method = "get",
            endpoint = "https://MinIO.Local:9000/s3/",
            bucket = "my-bucket",
            objectKey = "账本//my backup.zip",
            region = "",
            accessKey = " key ",
            secretKey = " secret ",
            payloadBytes = ByteArray(0),
            amzDate = "20261106T120000Z",
            useVirtualHostedStyle = true
        )
        assertEquals(
            "https://my-bucket.minio.local:9000/s3/%E8%B4%A6%E6%9C%AC/my%20backup.zip",
            customPort.url
        )
        assertEquals("my-bucket.minio.local:9000", customPort.hostHeader)
        val expectedAuth = referenceSigV4(
            method = "GET",
            host = "my-bucket.minio.local:9000",
            canonicalUri = "/s3/%E8%B4%A6%E6%9C%AC/my%20backup.zip",
            region = "auto",
            accessKey = "key",
            secretKey = "secret",
            payloadBytes = ByteArray(0),
            amzDate = "20261106T120000Z"
        )
        assertEquals(expectedAuth, customPort.authorizationHeader)

        val defaultPortTarget = CloudSyncPolicy.resolveS3Target(
            endpoint = "https://s3.us-east-1.amazonaws.com:443",
            bucket = "s3",
            objectKey = "",
            useVirtualHostedStyle = true
        )
        assertEquals("s3.s3.us-east-1.amazonaws.com", defaultPortTarget.hostHeader)
        assertEquals("/${CloudSyncPolicy.DEFAULT_REMOTE_PATH}", defaultPortTarget.canonicalUri)
        assertEquals(
            "https://s3.s3.us-east-1.amazonaws.com/${CloudSyncPolicy.DEFAULT_REMOTE_PATH}",
            defaultPortTarget.url
        )
    }

    @Test
    fun signS3Request_rejectsInvalidEndpointBucketOrDate() {
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPolicy.resolveS3Target("not-a-url", "bucket", "key", true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPolicy.resolveS3Target("https://user:pass@s3.amazonaws.com", "bucket", "key", true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPolicy.resolveS3Target("https://s3.amazonaws.com", "", "key", true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPolicy.resolveS3Target("https://s3.amazonaws.com", "bad@bucket", "key", true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPolicy.resolveS3Target("https://s3.amazonaws.com", "bad/bucket", "key", false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPolicy.signS3Request(
                "GET", "https://s3.amazonaws.com", "bucket", "key",
                "us-east-1", "ak", "sk", ByteArray(0), "2026", true
            )
        }
    }

    @Test
    fun cloudSyncConfig_defaultsVirtualHostedStyleToFalseAndSupportsExplicitTrue() {
        val legacyConfig = ProfileStore.CloudSyncConfig(
            ProfileStore.CLOUD_PROTOCOL_S3,
            "https://s3.us-east-1.amazonaws.com",
            "ak",
            "sk",
            "bucket",
            "us-east-1",
            "RecordExpenses/sync.zip",
            false,
            "",
            ""
        )
        assertFalse(legacyConfig.useVirtualHostedStyle)

        val vhostConfig = ProfileStore.CloudSyncConfig(
            ProfileStore.CLOUD_PROTOCOL_S3,
            "https://oss-cn-hangzhou.aliyuncs.com",
            "ak",
            "sk",
            "bucket",
            "cn-hangzhou",
            "RecordExpenses/sync.zip",
            true,
            "",
            "",
            true
        )
        assertTrue(vhostConfig.useVirtualHostedStyle)
    }

    @Test
    fun expenseFingerprint_matchesIdenticalRecordAndDistinguishesDifferentOnes() {
        val fp1 = CloudSyncPolicy.expenseFingerprint("2026-11-06 12:00:00", 0, "餐饮", 25.5, "午饭", "个人账本")
        val fp2 = CloudSyncPolicy.expenseFingerprint("2026-11-06 12:00:00", 0, "餐饮", 25.5000001, "午饭", "个人账本")
        val fp3 = CloudSyncPolicy.expenseFingerprint("2026-11-06 12:00:00", 0, "餐饮", 26.0, "午饭", "个人账本")
        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)
    }

    private fun referenceSigV4(
        method: String,
        host: String,
        canonicalUri: String,
        region: String,
        accessKey: String,
        secretKey: String,
        payloadBytes: ByteArray,
        amzDate: String
    ): String {
        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xff) }

        fun hmac(key: ByteArray, data: String): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
        }

        val payloadHash = sha256(payloadBytes)
        val dateStamp = amzDate.take(8)
        val canonicalHeaders = "host:$host\nx-amz-content-sha256:$payloadHash\nx-amz-date:$amzDate\n"
        val signedHeaders = "host;x-amz-content-sha256;x-amz-date"
        val canonicalRequest = "$method\n$canonicalUri\n\n$canonicalHeaders\n$signedHeaders\n$payloadHash"
        val scope = "$dateStamp/$region/s3/aws4_request"
        val stringToSign = "AWS4-HMAC-SHA256\n$amzDate\n$scope\n${sha256(canonicalRequest.toByteArray(StandardCharsets.UTF_8))}"
        val kDate = hmac("AWS4$secretKey".toByteArray(StandardCharsets.UTF_8), dateStamp)
        val kRegion = hmac(kDate, region)
        val kService = hmac(kRegion, "s3")
        val kSigning = hmac(kService, "aws4_request")
        val signature = hmac(kSigning, stringToSign)
            .joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xff) }
        return "AWS4-HMAC-SHA256 Credential=$accessKey/$scope, SignedHeaders=$signedHeaders, Signature=$signature"
    }
}
