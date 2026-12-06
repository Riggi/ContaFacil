package com.upiicsa.contafacil

import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.cloud.CloudSessionPayload
import com.upiicsa.contafacil.data.cloud.CloudSyncConfig
import com.upiicsa.contafacil.data.cloud.HttpCloudSyncDataSource
import com.upiicsa.contafacil.domain.AccountCatalogSearch
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncAndCatalogTest {

    @Test
    fun cloudPayloadRoundTripsJsonIncludingGpsLocationAndFirebaseObjectEntries() {
        val original = CloudSessionPayload(
            workspaceId = "ws-01",
            company = "Empresa Prueba",
            period = "2026",
            elaboratedBy = "Ana",
            authorizedBy = "Luis",
            locationLabel = "CDMX (19.3958, -99.0916)",
            updatedAtMillis = 123456789L,
            entries = listOf(
                AccountEntry("id-1", "Caja", AccountRole.ACTIVO_CIRCULANTE, 12_500_00L),
                AccountEntry("id-2", "Ventas", AccountRole.VENTAS, 50_000_00L)
            )
        )

        val json = original.toJson()
        val parsed = CloudSessionPayload.fromJson(json)

        assertNotNull(parsed)
        assertEquals(original.workspaceId, parsed?.workspaceId)
        assertEquals(original.company, parsed?.company)
        assertEquals(original.locationLabel, parsed?.locationLabel)
        assertEquals(original.updatedAtMillis, parsed?.updatedAtMillis)
        assertEquals(2, parsed?.entries?.size)
        assertEquals("Caja", parsed?.entries?.get(0)?.accountName)
        assertEquals(AccountRole.VENTAS, parsed?.entries?.get(1)?.role)
        assertNull(CloudSessionPayload.fromJson("null"))

        // También soporta formato de objeto indexado de Firebase
        val firebaseObjectJson = """
            {
              "workspaceId": "ws-01",
              "company": "Firebase Obj",
              "period": "2026",
              "updatedAtMillis": 555,
              "entries": {
                "1": {"id": "b", "accountName": "Bancos", "role": "ACTIVO_CIRCULANTE", "amountCents": 2000, "sortOrder": 1},
                "0": {"id": "a", "accountName": "Caja", "role": "ACTIVO_CIRCULANTE", "amountCents": 1000, "sortOrder": 0}
              }
            }
        """.trimIndent()
        val parsedObj = CloudSessionPayload.fromJson(firebaseObjectJson)
        assertEquals(2, parsedObj?.entries?.size)
        assertEquals("Caja", parsedObj?.entries?.get(0)?.accountName)
        assertEquals("Bancos", parsedObj?.entries?.get(1)?.accountName)
    }

    @Test
    fun cloudPdfMediaPayloadSerializesBase64AndBuildsMediaEndpoints() {
        val media = CloudPdfMediaPayload.fromBytes(
            workspaceId = "equipo_esrsf",
            fileName = "Estados_Financieros.pdf",
            pdfBytes = "%PDF-1.4".toByteArray(),
            updatedAtMillis = 999L
        )
        val parsed = JSONObject(media.toJson())
        assertEquals("application/pdf", parsed.getString("mimeType"))
        assertEquals("Estados_Financieros.pdf", parsed.getString("fileName"))
        assertEquals(8, parsed.getInt("sizeBytes"))
        assertTrue(parsed.getString("base64Data").isNotBlank())

        val firebaseSource = HttpCloudSyncDataSource(
            CloudSyncConfig(
                baseUrl = "https://esrsf-nube-default-rtdb.firebaseio.com/",
                apiKey = ""
            )
        )
        assertEquals(
            "https://esrsf-nube-default-rtdb.firebaseio.com/esrsf_sessions/equipo_esrsf.json",
            firebaseSource.buildEndpointUrl("equipo_esrsf")
        )
        assertEquals(
            "https://esrsf-nube-default-rtdb.firebaseio.com/esrsf_media/equipo_esrsf/pdfs.json",
            firebaseSource.buildMediaListEndpointUrl("equipo_esrsf")
        )
        assertEquals(
            "https://esrsf-nube-default-rtdb.firebaseio.com/esrsf_media/equipo_esrsf/pdfs/pdf_999.json",
            firebaseSource.buildMediaItemEndpointUrl("equipo_esrsf", "pdf_999")
        )

        val listJson = """{"pdf_999": ${media.toJson()}}"""
        val parsedList = CloudPdfMediaPayload.parseListJson(listJson)
        assertEquals(1, parsedList.size)
        assertEquals("%PDF-1.4", String(parsedList.first().decodeBytes()!!))
    }

    @Test
    fun catalogSearchAndMoneyValidationWorkForEdgeCases() {
        val found = AccountCatalogSearch.filterTemplates("almacen")
        assertTrue(found.any { it.name == "Almacén" })

        assertTrue(AccountCatalogSearch.isReservedResultName("Utilidad del ejercicio"))
        assertFalse(AccountCatalogSearch.isReservedResultName("Utilidades acumuladas"))

        assertEquals(
            AccountRole.DEVOLUCIONES_VENTAS,
            AccountCatalogSearch.resolveCustomRole("Devoluciones sobre ventas", AccountRole.VENTAS)
        )

        assertEquals(1250050L, Money.parseToCents("12,500.50"))
        assertEquals(1250050L, Money.parseToCents("12500,50"))
        assertNull(Money.parseToCents("0"))
        assertNull(Money.parseToCents("-100"))
        assertNull(Money.parseToCents("12.345"))
        assertNull(Money.parseToCents(""))
    }
}
