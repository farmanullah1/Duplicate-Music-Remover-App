package com.example

import com.example.data.scan.DocumentSimilarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class DocumentSimilarityTest {

    @Test
    fun similarTextDocumentsHaveLowHammingDistanceAndHighJaccard() {
        val dir = createTempDirectory("doc_sim_test").toFile()
        try {
            val baseText = """
                Annual mobile storage optimization memorandum prepared for the core platform architecture group.
                Modern Android handsets accumulate substantial duplicate media across social messaging apps,
                browser download folders, offline document caches, and manual backup directories.
                Running deterministic cryptographic checksums paired with perceptual image hashing ensures
                near identical photos, audio tracks, and recurring invoices are surfaced safely without false positives.
                Before reclaiming space, every staged removal is archived in a reversible thirty day trash container
                preserving original paths and user metadata for instant recovery whenever needed.
            """.trimIndent()
            val editedText = baseText.replace("manual backup directories", "archived device folders")

            val fileA = File(dir, "audit_v1.txt").apply { writeText(baseText) }
            val fileB = File(dir, "audit_v2.txt").apply { writeText(editedText) }

            val hashA = DocumentSimilarity.computeSimHash(fileA.absolutePath, "txt")
            val hashB = DocumentSimilarity.computeSimHash(fileB.absolutePath, "txt")
            assertNotNull(hashA)
            assertNotNull(hashB)

            val dist = DocumentSimilarity.hammingDistance(hashA!!, hashB!!)
            val jaccard = DocumentSimilarity.jaccardSimilarity(fileA.absolutePath, "txt", fileB.absolutePath, "txt")
            assertTrue("Expected low Hamming distance <= 14, was $dist", dist <= 14)
            assertTrue("Expected high Jaccard >= 0.72, was $jaccard", jaccard >= 0.72f)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun unrelatedDocumentsHaveLowJaccardSimilarity() {
        val dir = createTempDirectory("doc_diff_test").toFile()
        try {
            val docA = File(dir, "recipe.txt").apply {
                writeText(
                    "Preheat the oven to 180 degrees Celsius and whisk together flour sugar butter eggs and vanilla extract until smooth batter forms in the mixing bowl."
                )
            }
            val docB = File(dir, "networking.txt").apply {
                writeText(
                    "Transmission control protocol congestion window scales dynamically with round trip latency across packet switched fiber backbone routers worldwide."
                )
            }

            val jaccard = DocumentSimilarity.jaccardSimilarity(docA.absolutePath, "txt", docB.absolutePath, "txt")
            assertTrue("Expected unrelated Jaccard < 0.15, was $jaccard", jaccard < 0.15f)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun pdfLiteralStringExtractorParsesParenthesizedTextAndMatchingCopies() {
        val dir = createTempDirectory("pdf_sim_test").toFile()
        try {
            val pdfContentA = "%PDF-1.4\n1 0 obj <<>> stream\nBT (Invoice 2026 Annual Storage Renewal Total Amount Customer Account Identifier) Tj (Alpha Bravo Charlie Delta Echo Foxtrot Golf Hotel India Juliet Kilo Lima Mike November) Tj ET\nendstream\n"
            val pdfContentB = "%PDF-1.4\n1 0 obj <<>> stream\nBT (Invoice 2026 Annual Storage Renewal Total Amount Customer Account Identifier) Tj (Alpha Bravo Charlie Delta Echo Foxtrot Golf Hotel India Juliet Kilo Lima Mike Revised) Tj ET\nendstream\n"

            val extracted = DocumentSimilarity.extractReadablePdfText(pdfContentA.toByteArray())
            assertTrue(extracted.contains("Invoice 2026 Annual Storage Renewal"))

            val pdfA = File(dir, "invoice_a.pdf").apply { writeText(pdfContentA) }
            val pdfB = File(dir, "invoice_b.pdf").apply { writeText(pdfContentB) }

            val hashA = DocumentSimilarity.computeSimHash(pdfA.absolutePath, "pdf")
            val hashB = DocumentSimilarity.computeSimHash(pdfB.absolutePath, "pdf")
            assertNotNull(hashA)
            assertNotNull(hashB)

            val jaccard = DocumentSimilarity.jaccardSimilarity(pdfA.absolutePath, "pdf", pdfB.absolutePath, "pdf")
            assertTrue("Expected matching PDF extracts jaccard >= 0.72, was $jaccard", jaccard >= 0.72f)
            assertEquals(true, DocumentSimilarity.isSupportedExtension("PDF"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
