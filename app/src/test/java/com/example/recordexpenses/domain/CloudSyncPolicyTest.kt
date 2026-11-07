package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
        val signed = CloudSyncPolicy.signS3Request(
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
        assertEquals(
            "https://s3.us-east-1.amazonaws.com/my-ledger-bucket/RecordExpenses/record-expenses-sync.zip",
            signed.url
        )
        assertEquals("s3.us-east-1.amazonaws.com", signed.hostHeader)
        assertTrue(signed.authorizationHeader.startsWith("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20261106/us-east-1/s3/aws4_request"))
        assertTrue(signed.authorizationHeader.contains("SignedHeaders=host;x-amz-content-sha256;x-amz-date"))
    }

    @Test
    fun expenseFingerprint_matchesIdenticalRecordAndDistinguishesDifferentOnes() {
        val fp1 = CloudSyncPolicy.expenseFingerprint("2026-11-06 12:00:00", 0, "餐饮", 25.5, "午饭", "个人账本")
        val fp2 = CloudSyncPolicy.expenseFingerprint("2026-11-06 12:00:00", 0, "餐饮", 25.5000001, "午饭", "个人账本")
        val fp3 = CloudSyncPolicy.expenseFingerprint("2026-11-06 12:00:00", 0, "餐饮", 26.0, "午饭", "个人账本")
        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)
    }
}
